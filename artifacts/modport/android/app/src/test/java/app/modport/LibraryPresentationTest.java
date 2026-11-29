package app.modport;

import android.app.Dialog;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LibraryPresentationTest {
    Context context;ModStore store;
    @Before public void seed() throws Exception {
        context=RuntimeEnvironment.getApplication();store=new ModStore(context);
        context.getSharedPreferences("recomp_browser",0).edit().clear().commit();
        store.state.put("emulators",new JSONArray()).put("catalogVersion",1).put("showUnavailableArtwork",true)
                .put("recomps",new JSONArray().put(entry("badge-fixture","Badge Fixture","test.primary")));store.save();
    }
    private JSONObject entry(String id,String name,String pkg) throws Exception {
        return new JSONObject().put("id",id+"#author/project").put("gameId",id).put("name",name)
                .put("package",pkg).put("platform","Nintendo 64").put("type","recomp").put("repo","author/project")
                .put("art",new JSONObject()).put("requirements",new JSONObject()).put("addedAt","").put("downloads",0);
    }
    private void install(String pkg,String name,boolean game) {
        PackageInfo info=new PackageInfo();info.packageName=pkg;info.versionName="1.0";
        info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=pkg;
        info.applicationInfo.nonLocalizedLabel=name;info.applicationInfo.enabled=true;
        info.applicationInfo.category=game?ApplicationInfo.CATEGORY_GAME:ApplicationInfo.CATEGORY_PRODUCTIVITY;
        org.robolectric.shadows.ShadowPackageManager pm=Shadows.shadowOf(context.getPackageManager());pm.installPackage(info);
        pm.setApplicationIcon(pkg,context.getDrawable(R.drawable.ic_modport));
        ResolveInfo resolve=new ResolveInfo();resolve.activityInfo=new ActivityInfo();resolve.activityInfo.applicationInfo=info.applicationInfo;
        resolve.activityInfo.packageName=pkg;resolve.activityInfo.name=pkg+".Main";resolve.activityInfo.enabled=true;resolve.activityInfo.exported=true;
        pm.addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),resolve);
    }
    private View layout(MainActivity activity) {
        View root=activity.findViewById(android.R.id.content);
        for(int i=0;i<2;i++){
            root.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
            root.layout(0,0,1920,1080);Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        return root;
    }
    @Test public void badgeUsesAnInstalledBuildNotJustCatalogOrReceiptState() throws Exception {
        JSONObject alternate=entry("badge-fixture","Badge Fixture","test.alternate").put("id","badge-fixture#author/alternate").put("repo","author/alternate");
        store.recomps().put(alternate);store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Recomps");
        View root=layout(activity);View tile=root.findViewWithTag("recomp:badge-fixture");assertNotNull(tile);
        assertFalse(tile.getContentDescription().toString().contains(", installed"));
        install("test.alternate","Badge Fixture",true);activity.refreshGameLibrary();root=layout(activity);
        tile=root.findViewWithTag("recomp:badge-fixture");assertTrue(tile.getContentDescription().toString().contains(", installed"));
        assertEquals("The badge must not add another text row to cover-only tiles",1,((ViewGroup)tile).getChildCount());
        activity.finish();
    }
    @Test public void installedBadgeActuallyDrawsAndClearsWithoutChangingTheCover() {
        CoverView cover=new CoverView(context);Bitmap art=Bitmap.createBitmap(400,600,Bitmap.Config.ARGB_8888);art.eraseColor(Color.BLUE);
        cover.setImageBitmap(art);cover.measure(View.MeasureSpec.makeMeasureSpec(400,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));
        cover.layout(0,0,400,600);int[] original=pixels(cover);
        cover.setInstalled(true);int[] installed=pixels(cover);int changed=0;
        for(int i=0;i<original.length;i++)if(original[i]!=installed[i])changed++;
        assertTrue("Installed must be visibly drawn over the fitted artwork",changed>100);
        cover.setInstalled(false);assertArrayEquals(original,pixels(cover));
    }
    private int[] pixels(View view){
        Bitmap bitmap=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));int[] result=new int[view.getWidth()*view.getHeight()];
        bitmap.getPixels(result,0,view.getWidth(),0,0,view.getWidth(),view.getHeight());return result;
    }
    @Test public void detailsOnlyLinkToTheProjectWithoutRemovingCatalogProvenance() throws Exception {
        store.recomps().getJSONObject(0).put("sourcePage","https://openportsgames.com/en/example")
                .put("catalogs",new JSONArray().put(new JSONObject().put("name","Recompa").put("url","https://recompa.com/example"))
                        .put(new JSONObject().put("name","OpenPorts Games").put("url","https://openportsgames.com/en/example")));
        store.save();MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Recomps");
        layout(activity).findViewWithTag("recomp:badge-fixture").performClick();
        Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();View page=dialog.getWindow().getDecorView();
        assertNull(text(page,"Recompa"));assertNull(text(page,"OpenPorts Games"));assertNull(text(page,"Setup guide"));
        assertEquals(1,count(page,"Project page"));text(page,"Project page").performClick();
        Intent link=Shadows.shadowOf(activity).getNextStartedActivity();assertEquals("https://github.com/author/project",link.getDataString());
        assertEquals(2,new ModStore(context).recomps().getJSONObject(0).getJSONArray("catalogs").length());
        dialog.dismiss();activity.finish();
    }
    @Test public void homeContainsGamesButNotSavedOrRecognizedEmulators() throws Exception {
        install("test.game","Regular Game",true);install("test.primary","Badge Fixture",false);
        install("test.custom.emulator","Custom Emulator",true);install("com.github.stenzek.duckstation","DuckStation",true);
        install("test.arcade","Emulator Arcade",true);install("test.utility","Utility",false);
        store.state.put("emulators",new JSONArray().put("test.custom.emulator"));store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(3,activity.gameCount());JSONArray games=activity.installedGameApps();assertEquals(3,games.length());
        java.util.Set<String> packages=new java.util.HashSet<>();
        for(int i=0;i<games.length();i++)packages.add(games.getJSONObject(i).getString("package"));
        assertTrue(packages.contains("test.game"));assertTrue(packages.contains("test.primary"));assertTrue(packages.contains("test.arcade"));
        assertFalse(packages.contains("test.custom.emulator"));assertFalse(packages.contains("com.github.stenzek.duckstation"));assertFalse(packages.contains("test.utility"));
        assertEquals(3,((HorizontalGameShelf)layout(activity).findViewWithTag("installedShelf")).itemCount());
        activity.navigate("Emulators");assertEquals(1,((HorizontalGameShelf)layout(activity).findViewWithTag("emulatorShelf")).itemCount());
        activity.finish();
    }
    private View text(View view,String expected){
        if(view instanceof TextView&&expected.contentEquals(((TextView)view).getText()))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){View found=text(((ViewGroup)view).getChildAt(i),expected);if(found!=null)return found;}
        return null;
    }
    private int count(View view,String expected){
        int result=view instanceof TextView&&expected.contentEquals(((TextView)view).getText())?1:0;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)result+=count(((ViewGroup)view).getChildAt(i),expected);
        return result;
    }
}
