package app.modport;

import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

/** Renders the real Android Views, not a web approximation of the APK. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NativeAppearanceTest {
    Context context;
    ModStore store;
    File output;
    @Before public void seed() throws Exception {
        context=RuntimeEnvironment.getApplication();
        context.getSharedPreferences("recomp_browser",0).edit().clear().commit();
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class,"SUPPORTED_ABIS",
                new String[]{"arm64-v8a","armeabi-v7a"});
        Shadows.shadowOf(context.getPackageManager()).setApplicationIcon(context.getPackageName(),context.getDrawable(R.drawable.ic_modport));
        new File(context.getFilesDir(),"modport.json").delete();
        new File(context.getFilesDir(),"modport.json.bak").delete();
        store=new ModStore(context);
        File snapshot=new File(System.getProperty("modport.catalogFixture","/nonexistent"));
        JSONArray entries=new JSONArray();
        if(snapshot.isFile()) {
            JSONArray catalog=RecompCatalog.parse(new String(Files.readAllBytes(snapshot.toPath()),"UTF-8"));
            Set<String> names=new HashSet<>();
            for(int i=0;i<catalog.length()&&entries.length()<20;i++){
                JSONObject entry=catalog.getJSONObject(i);
                if(!Artwork.source(entry,"cover").isEmpty()&&names.add(entry.getString("name")))entries.put(entry);
            }
            File fixtures=new File(snapshot.getParentFile(),"artwork-fixtures");
            for(int i=0;i<entries.length();i++)for(String kind:new String[]{"cover","hero"}) {
                String url=Artwork.source(entries.getJSONObject(i),kind);if(url.isEmpty())continue;
                File target=Artwork.cacheFile(context,url),fixture=new File(fixtures,target.getName());
                if(fixture.isFile()){
                    target.getParentFile().mkdirs();
                    Files.copy(fixture.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
                }else entries.getJSONObject(i).remove("art"); // Tests never fetch artwork over the network.
            }
            output=new File(snapshot.getParentFile(),"native-previews");output.mkdirs();
        }
        if(entries.length()==0) {
            for(int i=0;i<8;i++)entries.put(new JSONObject().put("id","sample-"+i).put("name","Sample game "+i)
                    .put("platform","Nintendo 64").put("type","recomp").put("package","com.example.game"+i)
                    .put("version","v1.0").put("repo","author/game"+i).put("art",new JSONObject()));
        }
        // An explicit empty art object keeps fixture-only rendering from triggering a catalog refresh.
        for(int i=0;i<entries.length();i++){
            if(!entries.getJSONObject(i).has("art"))entries.getJSONObject(i).put("art",new JSONObject());
            if(!entries.getJSONObject(i).has("downloads"))entries.getJSONObject(i).put("downloads",-1);
        }
        store.state.put("recomps",entries).put("recompFetchedAt",System.currentTimeMillis());store.save();
    }
    @Test public void landscapeScreensRenderRealNativeViews() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        for(String tab:new String[]{"Home","Recomps","Games","ROMs","Emulators","Downloads","Settings","Library"}) {
            activity.navigate(tab);
            render(activity,tab.toLowerCase(Locale.ROOT)+"-landscape",1920,1080);
            assertNotNull(findText(activity.findViewById(android.R.id.content),"MODPORT"));
        }
        activity.finish();
    }
    @Test @Config(qualifiers="w411dp-h891dp-port-xhdpi")
    public void portraitCatalogAndHomeRender() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        for(String tab:new String[]{"Home","Recomps"}) {
            activity.navigate(tab);render(activity,tab.toLowerCase(Locale.ROOT)+"-portrait",822,1782);
        }
        activity.finish();
    }
    @Test public void savedLightModeRendersAlongsideDefaultDarkMode() throws Exception {
        store.state.put("appearance","light");store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(activity.isLightAppearance());
        for(String tab:new String[]{"Home","Recomps","Emulators","Downloads","Settings"}){
            activity.navigate(tab);render(activity,tab.toLowerCase(Locale.ROOT)+"-light-landscape",1920,1080);
        }
        activity.finish();
    }
    @Test public void landscapeHasVisibleArtworkTilesAndControllerFocus() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Recomps");
        View root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        List<ImageView> images=new ArrayList<>();findImages(root,images);
        assertTrue("Expected game artwork and app icons",images.size()>8);
        boolean visibleTile=false;
        for(ImageView image:images) {
            Rect bounds=new Rect();
            if(image.getHeight()>120&&image.getGlobalVisibleRect(bounds)&&bounds.height()>=image.getHeight()-4)visibleTile=true;
        }
        assertTrue("A complete artwork tile must be visible without scrolling",visibleTile);
        TextView home=findText(root,"Home");assertNotNull(home);assertTrue(home.isFocusable());
        assertTrue(home.requestFocusFromTouch());assertTrue(home.hasFocus());
        activity.navigate("Home");activity.finish();
    }
    @Test public void installedGameTilesKeepTheirAppIconsAndLaunchActions() throws Exception {
        org.robolectric.shadows.ShadowPackageManager pm=Shadows.shadowOf(context.getPackageManager());
        for(int i=0;i<2;i++) {
            android.content.pm.PackageInfo pkg=new android.content.pm.PackageInfo();
            pkg.packageName="com.example.installedgame"+i;pkg.versionName="1.0";
            pkg.applicationInfo=new android.content.pm.ApplicationInfo();
            pkg.applicationInfo.packageName=pkg.packageName;pkg.applicationInfo.nonLocalizedLabel="Installed game "+i;
            pkg.applicationInfo.category=android.content.pm.ApplicationInfo.CATEGORY_GAME;
            pkg.applicationInfo.enabled=true;pm.installPackage(pkg);
            pm.setApplicationIcon(pkg.packageName,context.getDrawable(R.drawable.ic_modport));
            android.content.pm.ResolveInfo launch=new android.content.pm.ResolveInfo();
            launch.activityInfo=new android.content.pm.ActivityInfo();
            launch.activityInfo.packageName=pkg.packageName;launch.activityInfo.name=pkg.packageName+".Main";
            launch.activityInfo.applicationInfo=pkg.applicationInfo;
            pm.addResolveInfoForIntent(new android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER),launch);
        }
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Games");
        View root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        assertNotNull(findText(root,"Installed game 0"));assertNotNull(findText(root,"Installed game 1"));
        List<ImageView> icons=new ArrayList<>();findImages(root,icons);assertTrue(icons.size()>=3);
        assertNotNull(findText(root,"Open"));assertNull(findText(root,"Mods"));
        activity.finish();
    }
    private void render(MainActivity activity,String name,int width,int height) throws Exception {
        View root=activity.findViewById(android.R.id.content);layout(root,width,height);
        // Artwork is asynchronous; drain completed cache decodes without waiting on network.
        Thread.sleep(200);Shadows.shadowOf(Looper.getMainLooper()).idle();layout(root,width,height);
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);root.draw(new Canvas(bitmap));
        assertTrue(bitmap.getWidth()>0);
        if(output!=null)try(OutputStream out=new FileOutputStream(new File(output,name+".png"))){
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        bitmap.recycle();
    }
    private static void layout(View root,int width,int height){
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
    }
    private void findImages(View view,List<ImageView> images){
        if(view instanceof ImageView)images.add((ImageView)view);
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)findImages(((ViewGroup)view).getChildAt(i),images);
    }
    private TextView findText(View view,String text){
        if(view instanceof TextView&&((TextView)view).getText().toString().equals(text))return (TextView)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            TextView found=findText(((ViewGroup)view).getChildAt(i),text);if(found!=null)return found;
        }
        return null;
    }
}
