package app.modport;

import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.RecyclerView;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import java.io.File;
import java.time.Duration;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BrowserDefaultsTest {
    Context context;ModStore store;
    @Before public void setup() throws Exception{
        context=RuntimeEnvironment.getApplication();
        new File(context.getFilesDir(),"modport.json").delete();new File(context.getFilesDir(),"modport.json.bak").delete();
        context.getSharedPreferences("recomp_browser",0).edit().clear().commit();
        store=new ModStore(context);seed(1000);
    }
    private void seed(int count) throws Exception{
        JSONArray entries=new JSONArray();
        for(int i=0;i<count;i++)entries.put(new JSONObject().put("id","fixture-"+i).put("gameId","fixture-"+i)
                .put("name",String.format(Locale.US,"Game %04d",i)).put("platform",i==0?"Xbox":"Nintendo 64")
                .put("type",i%2==0?"recomp":"source-port").put("repo","example/game"+i).put("art",new JSONObject())
                .put("downloads",i).put("addedAt","").put("requirements",new JSONObject()));
        store.state.put("recomps",entries).put("catalogVersion",1).put("showUnavailableArtwork",true);store.save();
    }
    @Test public void coldLaunchAlwaysUsesHomeAndHasNoStartPageOverride() throws Exception{
        ModStore oldSettings=new ModStore(context);oldSettings.state.put("startPage","Emulators");oldSettings.save();
        Bundle old=new Bundle();old.putString("tab","Recomps");
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup(old).get();
        assertEquals("Home",activity.currentTab());activity.navigate("Settings");
        assertNull(activity.findViewById(android.R.id.content).findViewWithTag("startPage"));
        activity.finish();MainActivity reopened=Robolectric.buildActivity(MainActivity.class).setup(old).get();
        assertEquals("Home",reopened.currentTab());reopened.finish();
    }
    @Test public void taskSelectionsSurviveSleepAndRestorationButOnlySortAndSettingsSurviveClosing() throws Exception{
        SharedPreferences preferences=context.getSharedPreferences("recomp_browser",0);
        preferences.edit().putString("platform","Xbox").putString("query","Game 0000").putString("status","Favorites")
                .putString("type","recomp").putString("compatibility","Meets requirements").putString("sort","Highest rated")
                .putStringSet("favorites",Collections.singleton("fixture-0")).commit();
        org.robolectric.android.controller.ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity=controller.get();activity.navigate("Recomps");
        View root=activity.findViewById(android.R.id.content);layout(root);
        Button selector=root.findViewWithTag("recompPlatformSelector");assertEquals("Platform: All  ▾",selector.getText().toString());
        HorizontalGameShelf shelf=root.findViewWithTag("recompShelf");assertEquals(1000,shelf.itemCount());
        for(String key:new String[]{"platform","query","status","type","compatibility","selectedGame"})assertFalse(key,preferences.contains(key));
        assertEquals("Highest rated",preferences.getString("sort",""));
        assertTrue(preferences.getStringSet("favorites",Collections.emptySet()).contains("fixture-0"));
        selector.performClick();AlertDialog platform=ShadowAlertDialog.getLatestAlertDialog();int xbox=-1;
        for(int i=0;i<platform.getListView().getCount();i++)if("Xbox".equals(platform.getListView().getAdapter().getItem(i)))xbox=i;
        assertTrue(xbox>=0);platform.getListView().performItemClick(null,xbox,xbox);layout(root);
        selector=root.findViewWithTag("recompPlatformSelector");assertEquals("Platform: Xbox  ▾",selector.getText().toString());
        assertEquals(1,((HorizontalGameShelf)root.findViewWithTag("recompShelf")).itemCount());
        activity.navigate("Home");activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);layout(root);
        assertEquals("Platform: Xbox  ▾",((Button)root.findViewWithTag("recompPlatformSelector")).getText().toString());
        HorizontalGameShelf beforeSleep=root.findViewWithTag("recompShelf");
        controller.pause().stop();controller.restart().start().resume().visible();
        assertSame(beforeSleep,activity.findViewById(android.R.id.content).findViewWithTag("recompShelf"));
        assertEquals("Recomps",activity.currentTab());assertEquals(1,beforeSleep.itemCount());
        Bundle sleepingTask=new Bundle();controller.pause().saveInstanceState(sleepingTask).stop().destroy();
        android.os.Parcel parcel=android.os.Parcel.obtain();parcel.writeBundle(sleepingTask);parcel.setDataPosition(0);
        Bundle restored=parcel.readBundle(MainActivity.class.getClassLoader());parcel.recycle();
        controller=Robolectric.buildActivity(MainActivity.class).setup(restored);activity=controller.get();
        assertEquals("Recomps",activity.currentTab());root=activity.findViewById(android.R.id.content);layout(root);
        assertEquals("Platform: Xbox  ▾",((Button)root.findViewWithTag("recompPlatformSelector")).getText().toString());
        assertEquals(1,((HorizontalGameShelf)root.findViewWithTag("recompShelf")).itemCount());
        controller.pause().stop().destroy();
        controller=Robolectric.buildActivity(MainActivity.class).setup();activity=controller.get();
        assertEquals("Home",activity.currentTab());activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);layout(root);
        assertEquals("Platform: All  ▾",((Button)root.findViewWithTag("recompPlatformSelector")).getText().toString());
        assertEquals(1000,((HorizontalGameShelf)root.findViewWithTag("recompShelf")).itemCount());
        assertEquals("Highest rated",preferences.getString("sort",""));
        assertTrue(preferences.getStringSet("favorites",Collections.emptySet()).contains("fixture-0"));
        assertTrue(new ModStore(context).showUnavailableArtwork());controller.pause().stop().destroy();
    }
    @Test public void everyCatalogEntryIsReachableWithoutBindingAllCoversOrMovingTheChrome() throws Exception{
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Recomps");
        View root=activity.findViewById(android.R.id.content);layout(root);
        HorizontalGameShelf shelf=root.findViewWithTag("recompShelf");
        assertEquals(1000,shelf.getAdapter().getItemCount());assertTrue(shelf.getChildCount()>0);assertTrue(shelf.getChildCount()<20);
        View controls=root.findViewWithTag("recompCollapsibleHeader");int height=controls.getHeight();
        shelf.scrollToPosition(990);layout(root);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));layout(root);
        shelf.focusIndex(990);layout(root);assertEquals(990,shelf.selectedIndex());
        RecyclerView.ViewHolder selected=shelf.findViewHolderForAdapterPosition(990);assertNotNull(selected);
        assertTrue(selected.itemView.hasFocus());
        assertTrue(selected.itemView.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT)));
        assertEquals(991,shelf.selectedIndex());
        selected.itemView.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_RIGHT));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));layout(root);
        assertEquals(991,shelf.selectedIndex());assertSame(shelf,root.findViewWithTag("recompShelf"));
        assertTrue(shelf.getChildCount()<20);assertEquals(height,controls.getHeight());assertEquals(View.VISIBLE,controls.getVisibility());
        activity.finish();
    }
    @Test public void homeUsesTheSameRecycledHorizontalShelfForInstalledGames() throws Exception{
        org.robolectric.shadows.ShadowPackageManager pm=Shadows.shadowOf(context.getPackageManager());
        for(int i=0;i<30;i++){
            String pkg="test.installed"+i;
            android.content.pm.PackageInfo info=new android.content.pm.PackageInfo();info.packageName=pkg;
            info.applicationInfo=new android.content.pm.ApplicationInfo();info.applicationInfo.packageName=pkg;
            info.applicationInfo.nonLocalizedLabel=String.format(Locale.US,"Installed %02d",i);
            info.applicationInfo.category=android.content.pm.ApplicationInfo.CATEGORY_GAME;info.applicationInfo.enabled=true;
            pm.installPackage(info);pm.setApplicationIcon(pkg,context.getDrawable(R.drawable.ic_modport));
            android.content.pm.ResolveInfo resolve=new android.content.pm.ResolveInfo();resolve.activityInfo=new android.content.pm.ActivityInfo();
            resolve.activityInfo.applicationInfo=info.applicationInfo;resolve.activityInfo.packageName=pkg;resolve.activityInfo.name=pkg+".Main";
            pm.addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),resolve);
        }
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();View root=activity.findViewById(android.R.id.content);layout(root);
        HorizontalGameShelf shelf=root.findViewWithTag("installedShelf");assertNotNull(shelf);assertEquals(30,shelf.itemCount());
        assertTrue(shelf.getChildCount()>0);assertTrue(shelf.getChildCount()<12);
        shelf.scrollToPosition(29);layout(root);shelf.focusIndex(29);layout(root);assertEquals(29,shelf.selectedIndex());activity.finish();
    }
    private void layout(View root){
        root.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
        root.layout(0,0,1920,1080);Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
}
