package app.modport;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;
import java.io.*;
import java.nio.file.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class RecompFeaturesTest {
    Context context;
    ModStore store;
    static final String SHA="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    @Before public void setup() throws Exception {
        context=RuntimeEnvironment.getApplication();
        new File(context.getFilesDir(),"modport.json").delete();
        new File(context.getFilesDir(),"modport.json.bak").delete();
        store=new ModStore(context);
    }
    JSONObject catalog() throws Exception {
        JSONObject asset=new JSONObject().put("name","game-arm64.apk")
                .put("url","https://github.com/author/game/releases/download/v1/game.apk").put("size",100).put("sha256",SHA);
        JSONObject release=new JSONObject().put("tag","v1").put("asset",asset);
        JSONObject fork=new JSONObject().put("repo","author/game").put("package","com.author.game").put("release",release);
        JSONObject port=new JSONObject().put("id","game").put("game","Test Game").put("type","recomp")
                .put("original_platform","n64").put("description","Requires your ROM.")
                .put("art",new JSONObject().put("cover","https://cdn2.steamgriddb.com/grid/example.png"))
                .put("requirements",new JSONObject().put("min_sdk",26))
                .put("forks",new JSONArray().put(fork));
        return new JSONObject().put("schema_version",1)
                .put("platforms",new JSONArray().put(new JSONObject().put("id","n64").put("name","Nintendo 64")))
                .put("ports",new JSONArray().put(port));
    }
    JSONObject entry() throws Exception{return RecompCatalog.parse(catalog().toString()).getJSONObject(0);}

    @Test public void parsesCatalogAndRetainsReleaseIntegrityFields() throws Exception {
        JSONArray entries=RecompCatalog.parse(catalog().toString());assertEquals(1,entries.length());
        JSONObject entry=entries.getJSONObject(0);
        assertEquals("Test Game",entry.getString("name"));
        assertEquals("Nintendo 64",entry.getString("platform"));
        assertEquals(SHA,entry.getString("sha256"));
        assertEquals("com.author.game",entry.getString("package"));
        assertEquals("v1",entry.getString("version"));
        assertEquals("https://cdn2.steamgriddb.com/grid/example.png",entry.getJSONObject("art").getString("cover"));
    }
    @Test public void rejectsUnknownSchemaAndNonAuthorDownloads() throws Exception {
        assertFalse(RecompCatalog.validRelease("author/game","http://github.com/author/game/releases/download/v1/game.apk"));
        assertFalse(RecompCatalog.validRelease("author/game","https://example.org/author/game/releases/download/v1/game.apk"));
        assertFalse(RecompCatalog.validRelease("author/game","https://github.com/other/game/releases/download/v1/game.apk"));
        assertFalse(RecompCatalog.validRelease("author/game","https://github.com/author/game.evil/releases/download/v1/game.apk"));
        JSONObject index=catalog().put("schema_version",2);
        try{RecompCatalog.parse(index.toString());fail("Expected schema rejection");}
        catch(IOException expected){}
    }
    @Test public void excludesMissingHashesAndNonApkAssets() throws Exception {
        JSONObject index=catalog();
        JSONObject asset=index.getJSONArray("ports").getJSONObject(0).getJSONArray("forks").getJSONObject(0)
                .getJSONObject("release").getJSONObject("asset");
        asset.put("sha256","");
        try{RecompCatalog.parse(index.toString());fail("Expected no valid releases");}catch(IOException expected){}
        asset.put("sha256",SHA).put("name","game.exe");
        try{RecompCatalog.parse(index.toString());fail("Expected no Android APK releases");}catch(IOException expected){}
    }
    @Test public void respectsAndroidVersionAndCpuRequirements() throws Exception {
        JSONObject entry=entry();
        assertFalse(RecompCatalog.incompatibility(entry,25,new String[]{"arm64-v8a"}).isEmpty());
        assertEquals("",RecompCatalog.incompatibility(entry,35,new String[]{"arm64-v8a"}));
        entry.getJSONObject("requirements").put("abi",new JSONArray().put("arm64-v8a"));
        assertFalse(RecompCatalog.incompatibility(entry,35,new String[]{"x86_64"}).isEmpty());
        assertEquals("",RecompCatalog.incompatibility(entry,35,new String[]{"arm64-v8a"}));
    }
    @Test public void enqueuesBackgroundDownloadAndKeepsPersistentReceipt() throws Exception {
        JSONObject entry=entry();
        RecompDownloads downloads=new RecompDownloads(context,store);downloads.enqueue(entry);
        assertEquals(1,store.recompDownloads().length());
        JSONObject record=store.recompDownloads().getJSONObject(0);
        DownloadManager manager=(DownloadManager)context.getSystemService(Context.DOWNLOAD_SERVICE);
        ShadowDownloadManager shadow=Shadows.shadowOf(manager);
        DownloadManager.Request request=shadow.getRequest(record.getLong("downloadId"));
        ShadowDownloadManager.ShadowRequest req=Shadows.shadowOf(request);
        assertEquals(entry.getString("url"),req.getUri().toString());
        assertTrue(req.getDestination().toString().endsWith(SHA+".apk"));
        assertEquals("application/vnd.android.package-archive",req.getMimeType());
        req.setStatus(DownloadManager.STATUS_RUNNING);req.setTotalSize(100);req.setBytesSoFar(25);
        assertEquals(25,downloads.status(record).downloaded);
        assertEquals(DownloadManager.STATUS_RUNNING,downloads.status(record).code);
        assertEquals(SHA,new ModStore(context).recompDownloads().getJSONObject(0).getString("sha256"));
        try{downloads.enqueue(entry);fail("Expected duplicate rejection");}catch(IOException expected){}
        downloads.remove(record);assertEquals(0,store.recompDownloads().length());
    }
    @Test public void checksumMismatchPreventsOpeningDownloadedApk() throws Exception {
        RecompDownloads downloads=new RecompDownloads(context,store);downloads.enqueue(entry());
        JSONObject record=store.recompDownloads().getJSONObject(0);
        DownloadManager manager=(DownloadManager)context.getSystemService(Context.DOWNLOAD_SERVICE);
        Shadows.shadowOf(Shadows.shadowOf(manager).getRequest(record.getLong("downloadId"))).setStatus(DownloadManager.STATUS_SUCCESSFUL);
        File file=new File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS),SHA+".apk");
        Files.write(file.toPath(),"wrong bytes".getBytes("UTF-8"));
        try{downloads.verify(record);fail("Expected checksum rejection");}
        catch(IOException expected){assertTrue(expected.getMessage().contains("Checksum mismatch"));}
    }
    @Test public void appIdentityIncludesAnIconAndLabel() {
        Shadows.shadowOf(context.getPackageManager()).setApplicationIcon(context.getPackageName(),context.getDrawable(R.drawable.ic_modport));
        LinearLayout identity=AppIcons.row(context,"Installed app",context.getPackageName(),20,MainActivity.NAVY);
        assertTrue(identity.getChildAt(0) instanceof ImageView);
        assertNotNull(((ImageView)identity.getChildAt(0)).getDrawable());
        assertEquals("Installed app",((TextView)identity.getChildAt(1)).getText().toString());
    }
    @Test public void artworkUsesCatalogImagesAndRejectsUntrustedOrInsecureUrls() throws Exception {
        JSONObject entry=entry();
        assertEquals("https://cdn2.steamgriddb.com/grid/example.png",Artwork.source(entry,"cover"));
        assertEquals(Artwork.source(entry,"cover"),Artwork.source(entry,"hero"));
        assertFalse(Artwork.validUrl("http://cdn2.steamgriddb.com/grid/example.png"));
        assertFalse(Artwork.validUrl("https://cdn2.steamgriddb.com.evil.test/image.png"));
        assertFalse(Artwork.validUrl("https://localhost/image.png"));
        assertFalse(Artwork.validUrl("https://cdn2.steamgriddb.com:8443/image.png"));
    }
    @Test public void romScreenHasNoRoutineSafetyCopy() {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("ROMs");
        String text=allText(activity.findViewById(android.R.id.content));
        assertFalse(text.contains("Read-only scans"));
        assertFalse(text.contains("No ROM files"));
        assertTrue(text.contains("Choose ROM folder"));
        activity.finish();
    }
    @Test public void recompsScreenRendersCachedListingsAndDownloadActions() throws Exception {
        JSONArray entries=RecompCatalog.parse(catalog().toString());
        entries.getJSONObject(0).put("art",new JSONObject());
        store.state.put("recomps",entries);store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("Recomps");
        String text=allText(activity.findViewById(android.R.id.content));
        assertTrue(text.contains("Test Game"));
        assertTrue(text.contains("Recomps"));
        assertTrue(text.toLowerCase(java.util.Locale.ROOT).contains("recompa"));
        View details=findDetails(activity.findViewById(android.R.id.content));
        assertNotNull(details);details.performClick();
        AlertDialog release=ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(allText(release.getWindow().getDecorView()).contains("Download APK"));
        release.dismiss();
        activity.navigate("Home");activity.finish();
    }
    @Test public void parsesCurrentPublicCatalogSnapshot() throws Exception {
        File snapshot=new File(System.getProperty("modport.catalogFixture","/nonexistent"));
        Assume.assumeTrue(snapshot.isFile());
        String json=new String(Files.readAllBytes(snapshot.toPath()),java.nio.charset.StandardCharsets.UTF_8);
        JSONArray entries=RecompCatalog.parse(json);
        assertTrue(entries.length()>100);
        System.out.println("Parsed "+entries.length()+" real Android release entries from Recompa.");
    }
    private String allText(View view) {
        StringBuilder text=new StringBuilder();
        if(view instanceof TextView)text.append(((TextView)view).getText()).append('\n');
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)text.append(allText(((ViewGroup)view).getChildAt(i)));
        return text.toString();
    }
    private View findDetails(View view) {
        if(view.isClickable()&&view.getContentDescription()!=null&&view.getContentDescription().toString().endsWith("details and download"))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View found=findDetails(((ViewGroup)view).getChildAt(i));if(found!=null)return found;
        }
        return null;
    }
}
