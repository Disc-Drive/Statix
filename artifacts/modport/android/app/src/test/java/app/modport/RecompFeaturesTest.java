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
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class RecompFeaturesTest {
    Context context;
    ModStore store;
    static final String SHA="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    @Before public void setup() throws Exception {
        context=RuntimeEnvironment.getApplication();
        context.getSharedPreferences("recomp_browser",0).edit().clear().commit();
        context.getSharedPreferences("artwork_health",0).edit().clear().commit();
        new File(context.getFilesDir(),"modport.json").delete();
        new File(context.getFilesDir(),"modport.json.bak").delete();
        store=new ModStore(context);
        store.state.put("catalogVersion",1).put("startPage","Recomps");store.save();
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
    @Test public void catalogLabelsStayEnglishRegardlessOfUpstreamTranslations() throws Exception {
        JSONObject index=catalog(),port=index.getJSONArray("ports").getJSONObject(0);
        port.put("original_platform","other").put("name","Test Game para Android")
                .put("i18n",new JSONObject().put("es",new JSONObject().put("description","Requiere tu juego.")));
        index.getJSONArray("platforms").put(new JSONObject().put("id","other").put("name","Otra"));
        JSONObject record=RecompCatalog.parse(index.toString()).getJSONObject(0);
        assertEquals("Other",record.getString("platform"));
        assertEquals("Test Game for Android",record.getString("portName"));
        assertEquals("Requires your ROM.",record.getString("description"));
    }
    @Test public void cachedLabelsAndFiltersMigrateWithoutChangingDownloadIntegrity() throws Exception {
        JSONObject record=entry().put("platform","Otra").put("portName","Test Game para Android");
        String id=record.getString("id");
        store.state.put("recomps",new JSONArray().put(record))
                .put("recompDownloads",new JSONArray().put(new JSONObject(record.toString()).put("downloadId",42)));
        store.save();
        context.getSharedPreferences("recomp_browser",0).edit().putString("platform","Otra").putString("sort","Highest rated").commit();
        ModStore restored=new ModStore(context);
        assertEquals("Other",restored.recomps().getJSONObject(0).getString("platform"));
        JSONObject receipt=restored.recompDownloads().getJSONObject(0);
        assertEquals("Other",receipt.getString("platform"));assertEquals(id,receipt.getString("id"));
        assertEquals(SHA,receipt.getString("sha256"));assertEquals(42,receipt.getLong("downloadId"));
        assertEquals("Other",context.getSharedPreferences("recomp_browser",0).getString("platform",""));
        assertEquals("Highest rated",context.getSharedPreferences("recomp_browser",0).getString("sort",""));
    }
    @Test public void coverArtworkPrefersPortraitSourcesAndHasAPortraitFallback() throws Exception {
        JSONObject record=entry().put("gameId","007-project-russia");String poster="https://images.igdb.com/igdb/image/upload/t_cover_big_2x/co3dlt.jpg";
        record.getJSONObject("art").put("igdb_cover",poster);
        assertEquals(poster,Artwork.source(record,"cover"));
        android.graphics.Bitmap portrait=android.graphics.Bitmap.createBitmap(20,30,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Bitmap landscape=android.graphics.Bitmap.createBitmap(30,20,android.graphics.Bitmap.Config.ARGB_8888);
        assertTrue(Artwork.portrait(portrait));assertFalse(Artwork.portrait(landscape));
        ImageView image=new ImageView(context);Artwork.bind(image,new JSONObject().put("name","No art"),"cover");
        assertEquals(200,image.getDrawable().getIntrinsicWidth());assertEquals(300,image.getDrawable().getIntrinsicHeight());
        portrait.recycle();landscape.recycle();
    }
    @Test public void verifiedWideBoxArtFitsPortraitFramesWithoutUsingRegionalAlternates() throws Exception {
        JSONObject record=entry().put("gameId","007-project-russia");
        String primary="https://images.igdb.com/igdb/image/upload/t_cover_big_2x/co3dlt.jpg";
        String alternate="https://cdn2.steamgriddb.com/grid/unverified-region.png";
        record.getJSONObject("art").put("cover",alternate).put("igdb_cover",primary).put("hero",primary);
        android.graphics.Bitmap wide=android.graphics.Bitmap.createBitmap(30,20,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Bitmap tall=android.graphics.Bitmap.createBitmap(20,30,android.graphics.Bitmap.Config.ARGB_8888);
        android.util.LruCache<String,android.graphics.Bitmap> cache=org.robolectric.util.ReflectionHelpers.getStaticField(Artwork.class,"MEMORY");
        cache.put(primary,wide);cache.put(alternate,tall);
        ImageView cover=new ImageView(context),hero=new ImageView(context);
        Artwork.bind(cover,record,"cover");Artwork.bind(hero,record,"hero");
        assertSame(wide,((android.graphics.drawable.BitmapDrawable)cover.getDrawable()).getBitmap());
        assertEquals(ImageView.ScaleType.FIT_CENTER,cover.getScaleType());
        assertSame(wide,((android.graphics.drawable.BitmapDrawable)hero.getDrawable()).getBitmap());
        cache.remove(primary);cache.remove(alternate);wide.recycle();tall.recycle();
    }
    @Test public void verifiedSquareBoxArtIsVisibleAndTallArtResetsItsScaleType() throws Exception {
        JSONObject record=entry().put("gameId","gen1recomp");
        String url=Artwork.source(record,"cover");
        android.graphics.Bitmap square=android.graphics.Bitmap.createBitmap(30,30,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Bitmap tall=android.graphics.Bitmap.createBitmap(20,30,android.graphics.Bitmap.Config.ARGB_8888);
        android.util.LruCache<String,android.graphics.Bitmap> cache=org.robolectric.util.ReflectionHelpers.getStaticField(Artwork.class,"MEMORY");
        ImageView cover=new ImageView(context);
        cache.put(url,square);Artwork.bind(cover,record,"cover");
        assertSame(square,((android.graphics.drawable.BitmapDrawable)cover.getDrawable()).getBitmap());
        assertEquals(ImageView.ScaleType.FIT_CENTER,cover.getScaleType());
        cache.put(url,tall);Artwork.bind(cover,record,"cover");
        assertSame(tall,((android.graphics.drawable.BitmapDrawable)cover.getDrawable()).getBitmap());
        assertEquals(ImageView.ScaleType.FIT_CENTER,cover.getScaleType());
        cache.remove(url);square.recycle();tall.recycle();
    }
    @Test public void catalogDatesAndNumbersStayEnglishOnASpanishDevice() throws Exception {
        java.util.Locale previous=java.util.Locale.getDefault();
        try{
            java.util.Locale.setDefault(new java.util.Locale("es","ES"));
            JSONObject record=entry().put("publishedAt","2026-01-01T15:00:00Z").put("downloads",1234)
                    .put("rating",4.5).put("ratingCount",2);
            assertTrue(RecompBrowse.stats(record,"Recently updated").contains("Jan"));
            assertTrue(RecompBrowse.stats(record,"Most downloaded").startsWith("1,234"));
            assertTrue(RecompBrowse.stats(record,"Highest rated").startsWith("4.5"));
        }finally{java.util.Locale.setDefault(previous);}
    }
    @Test public void classicEditionCoversCannotUseSwitchOrRemakeArtwork() throws Exception {
        JSONObject original=entry().put("gameId","soh").put("platformId","n64");
        String n64=Artwork.source(original,"cover");
        assertTrue(n64.contains("Nintendo_64"));assertFalse(n64.contains("cocv5r"));
        JSONObject modern=entry().put("gameId","ankanative-ocarina").put("platformId","switch2");
        assertTrue(Artwork.source(modern,"cover").contains("cocv5r"));
        original.put("platformId","switch2");assertEquals("",Artwork.source(original,"cover"));
        assertTrue(Artwork.source(entry().put("gameId","2ship2harkinian").put("platformId","n64"),"cover").contains("Nintendo_64"));
        assertTrue(Artwork.source(entry().put("gameId","cubeevil4").put("platformId","gamecube"),"cover").contains("GameCube"));
        assertEquals("Digimon World 3",EnglishCatalog.title(entry().put("gameId","dw3-ds"),"Digimon World"));
    }
    @Test public void missingAndFailedSourcesStayUnavailableUntilTheyRecover() throws Exception {
        assertFalse(store.showUnavailableArtwork());
        assertFalse(Artwork.available(context,entry()));
        JSONObject verified=entry().put("gameId","007-project-russia");
        String url=Artwork.source(verified,"cover");assertTrue(Artwork.available(context,verified));
        JSONObject cachedWithoutProviderArt=new JSONObject(verified.toString());cachedWithoutProviderArt.remove("art");
        assertEquals(url,Artwork.source(cachedWithoutProviderArt,"cover"));
        Artwork.outcome(context,url,false);assertFalse(Artwork.available(context,verified));
        assertTrue(context.getSharedPreferences("artwork_health",0).getStringSet("failed",Collections.emptySet()).contains(url));
        Artwork.outcome(context,url,true);assertTrue(Artwork.available(context,verified));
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
        JSONObject entry=entry().put("gameId","007-project-russia");
        assertEquals("https://images.igdb.com/igdb/image/upload/t_cover_big_2x/co3dlt.jpg",Artwork.source(entry,"cover"));
        assertEquals(Artwork.source(entry,"cover"),Artwork.source(entry,"hero"));
        assertFalse(Artwork.validUrl("http://cdn2.steamgriddb.com/grid/example.png"));
        assertFalse(Artwork.validUrl("https://cdn2.steamgriddb.com.evil.test/image.png"));
        assertFalse(Artwork.validUrl("https://localhost/image.png"));
        assertFalse(Artwork.validUrl("https://cdn2.steamgriddb.com:8443/image.png"));
    }
    @Test public void actualSpanishTitlesAreCorrectedInFreshAndCachedEntries() throws Exception {
        String[][] values={{"gen1recomp","Pokémon Rojo y Azul","Pokémon Red & Blue"},
                {"gen2recomped","Pokémon Oro y Plata","Pokémon Gold & Silver"},
                {"devilutionx","Diablo y Hellfire","Diablo & Hellfire"},
                {"igor","Igor: Objetivo Uikokahonia","Igor: Objective Uikokahonia"}};
        JSONArray records=new JSONArray();
        for(String[] value:values){
            JSONObject index=catalog(),port=index.getJSONArray("ports").getJSONObject(0);
            port.put("id",value[0]).put("game",value[1]);
            assertEquals(value[2],RecompCatalog.parse(index.toString()).getJSONObject(0).getString("name"));
            records.put(entry().put("id",value[0]+"#author/game").put("gameId",value[0]).put("name",value[1]));
        }
        store.state.put("recomps",records).put("recompDownloads",new JSONArray(records.toString()));store.save();
        ModStore restored=new ModStore(context);
        for(int i=0;i<values.length;i++){
            assertEquals(values[i][2],restored.recomps().getJSONObject(i).getString("name"));
            assertEquals(values[i][2],restored.recompDownloads().getJSONObject(i).getString("name"));
            assertEquals(SHA,restored.recompDownloads().getJSONObject(i).getString("sha256"));
        }
    }
    @Test public void unknownAndWrongReleaseArtworkCannotBypassEnglishReview() throws Exception {
        JSONObject record=entry().put("gameId","gen1recomp");
        record.getJSONObject("art").put("cover","https://cdn2.steamgriddb.com/grid/spanish.png")
                .put("igdb_cover","https://images.igdb.com/igdb/image/upload/t_cover_big_2x/co7k6q.jpg")
                .put("logo","https://cdn2.steamgriddb.com/logo/spanish.png");
        assertTrue(Artwork.source(record,"cover").contains("1465_us-Pokemon-Red-Version"));
        assertEquals("",Artwork.source(record,"logo"));
        record.put("gameId","new-unreviewed-game");
        assertEquals("",Artwork.source(record,"cover"));assertEquals("",Artwork.source(record,"hero"));
        assertEquals("",Artwork.source(record,"logo"));
    }
    @Test public void retiredRomScreenRedirectsToEmulators() {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("ROMs");
        String text=allText(activity.findViewById(android.R.id.content));
        assertFalse(text.contains("Read-only scans"));
        assertFalse(text.contains("No ROM files"));
        assertFalse(text.contains("Add folder"));assertTrue(text.contains("Add emulator"));
        assertEquals("Emulators",activity.currentTab());
        activity.finish();
    }
    @Test public void recompsScreenRendersCachedListingsAndDownloadActions() throws Exception {
        JSONArray entries=RecompCatalog.parse(catalog().toString());
        entries.getJSONObject(0).put("art",new JSONObject());
        store.state.put("recomps",entries).put("showUnavailableArtwork",true);store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("Recomps");
        String text=allText(activity.findViewById(android.R.id.content));
        assertTrue(text.contains("Test Game"));
        assertTrue(text.contains("STATIX"));
        View details=findDetails(activity.findViewById(android.R.id.content));
        assertNotNull(details);details.performClick();
        Dialog release=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(allText(release.getWindow().getDecorView()).contains("Install"));
        release.dismiss();
        activity.navigate("Home");activity.finish();
    }
    @Test public void parsesCurrentPublicCatalogSnapshot() throws Exception {
        File snapshot=new File(System.getProperty("modport.catalogFixture","/nonexistent"));
        Assume.assumeTrue(snapshot.isFile());
        String json=new String(Files.readAllBytes(snapshot.toPath()),java.nio.charset.StandardCharsets.UTF_8);
        JSONArray entries=RecompCatalog.parse(json);
        assertTrue(entries.length()>100);
        Set<String> covered=new java.util.HashSet<>(),games=new java.util.HashSet<>();
        for(int i=0;i<entries.length();i++){
            JSONObject entry=entries.getJSONObject(i);String key=RecompLibrary.key(entry);games.add(key);
            if(!Artwork.source(entry,"cover").isEmpty())covered.add(key);
        }
        assertTrue("Real cover coverage must not collapse back to a tiny allowlist",covered.size()>500);
        assertTrue("Most catalog games should have English covers",covered.size()>.70*games.size());
        System.out.println("English covers available for "+covered.size()+" of "+games.size()+" games.");
        System.out.println("Parsed "+entries.length()+" real Android release entries from Recompa.");
    }
    private String allText(View view) {
        StringBuilder text=new StringBuilder();
        if(view instanceof TextView)text.append(((TextView)view).getText()).append('\n');
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)text.append(allText(((ViewGroup)view).getChildAt(i)));
        return text.toString();
    }
    private View findDetails(View view) {
        if(view.getId()==android.R.id.content){
            for(int pass=0;pass<2;pass++){
                view.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
                view.layout(0,0,1920,1080);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            }
        }
        if(view.isClickable()&&view.getTag() instanceof String&&view.getTag().toString().startsWith("recomp:"))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View found=findDetails(((ViewGroup)view).getChildAt(i));if(found!=null)return found;
        }
        return null;
    }
}
