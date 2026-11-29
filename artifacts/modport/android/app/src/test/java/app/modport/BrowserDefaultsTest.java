package app.modport;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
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
    @Test public void shoulderEntryFocusesTheFirstCoverButSleepAndTaskRestoreKeepTheCurrentCover() throws Exception{
        org.robolectric.android.controller.ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity=controller.get();layout(activity.findViewById(android.R.id.content));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_R1));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BUTTON_R1));
        assertEquals("Recomps",activity.currentTab());View root=activity.findViewById(android.R.id.content);layout(root);
        HorizontalGameShelf shelf=root.findViewWithTag("recompShelf");
        View first=shelf.findViewHolderForAdapterPosition(0).itemView;
        assertTrue("Entry focus belongs to the first cover, not the toolbar or bottom navigation",first.hasFocus());
        assertSame(first,root.findFocus());
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_RIGHT));
        layout(root);assertEquals(1,shelf.selectedIndex());
        controller.pause().stop();controller.restart().start().resume().visible();layout(root);
        assertSame(shelf,root.findViewWithTag("recompShelf"));assertEquals(1,shelf.selectedIndex());
        assertTrue(shelf.findViewHolderForAdapterPosition(1).itemView.hasFocus());
        Bundle saved=new Bundle();controller.pause().saveInstanceState(saved).stop().destroy();
        controller=Robolectric.buildActivity(MainActivity.class).setup(saved);activity=controller.get();
        root=activity.findViewById(android.R.id.content);layout(root);shelf=root.findViewWithTag("recompShelf");
        assertEquals(1,shelf.selectedIndex());assertTrue(shelf.findViewHolderForAdapterPosition(1).itemView.hasFocus());
        activity.navigate("Home");activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);layout(root);
        shelf=root.findViewWithTag("recompShelf");assertEquals(0,shelf.selectedIndex());
        first=shelf.findViewHolderForAdapterPosition(0).itemView;assertTrue(first.hasFocus());
        assertTrue(first.requestFocusFromTouch());
        View above=first.focusSearch(View.FOCUS_UP);assertNotNull("The toolbar must still be reachable",above);
        assertTrue(above.requestFocusFromTouch());assertFalse(first.hasFocus());
        View search=description(root,"Search");search.performClick();layout(root);
        assertTrue(description(root,"Search games, platforms or projects").hasFocus());
        controller.pause().stop().destroy();
    }
    @Test public void toolbarSymbolsAreCenteredIndependentlyOfFontBaselines(){
        for(ToolbarIconDrawable.Kind kind:ToolbarIconDrawable.Kind.values()){
            ToolbarIconDrawable icon=new ToolbarIconDrawable(kind,Color.WHITE,48);icon.setBounds(0,0,48,48);
            Bitmap bitmap=Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888);icon.draw(new Canvas(bitmap));
            int left=48,top=48,right=-1,bottom=-1;
            for(int y=0;y<48;y++)for(int x=0;x<48;x++)if(Color.alpha(bitmap.getPixel(x,y))>40){
                left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
            }
            assertTrue(kind+" must draw a visible symbol",right>left&&bottom>top);
            assertEquals(kind+" horizontal centering",24,(left+right+1)/2f,1.5f);
            assertEquals(kind+" vertical centering",24,(top+bottom+1)/2f,1.5f);
        }
    }
    private View description(View view,String label){
        if(label.contentEquals(view.getContentDescription()==null?"":view.getContentDescription()))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View found=description(((ViewGroup)view).getChildAt(i),label);if(found!=null)return found;
        }
        return null;
    }
    private void layout(View root){
        root.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
        root.layout(0,0,1920,1080);Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
}
