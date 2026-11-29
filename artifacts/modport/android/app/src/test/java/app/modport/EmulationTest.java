package app.modport;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;
import java.io.*;
import java.nio.file.Files;
import java.util.concurrent.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class EmulationTest {
    Context context;
    ModStore store;
    InstallerTest.SandboxProvider provider;
    JSONObject rom;
    File file;
    static final String PKG="com.example.emulator";
    @Before public void setup() throws Exception {
        context=RuntimeEnvironment.getApplication();
        new File(context.getFilesDir(),"modport.json").delete();
        new File(context.getFilesDir(),"modport.json.bak").delete();
        provider=new InstallerTest.SandboxProvider();
        ProviderInfo info=new ProviderInfo();info.authority="app.modport.test";
        info.exported=true;info.grantUriPermissions=true;
        info.readPermission="android.permission.MANAGE_DOCUMENTS";info.writePermission="android.permission.MANAGE_DOCUMENTS";
        provider.attachInfo(context,info);
        ShadowContentResolver.registerProviderInternal(info.authority,provider);
        file=new File(provider.root,"handheld.gba");Files.write(file.toPath(),"original ROM".getBytes("UTF-8"));
        Uri uri=DocumentsContract.buildDocumentUriUsingTree(Uri.parse("content://app.modport.test/tree/root"),"root/handheld.gba");
        rom=new JSONObject().put("name","handheld.gba").put("uri",uri.toString()).put("system","Game Boy Advance");
        store=new ModStore(context);
    }
    @Test public void darkDefaultAndAppearanceChoiceSurviveReopen() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertFalse(activity.isLightAppearance());assertTrue(Color.luminance(MainActivity.PAPER)<0.05);
        activity.navigate("Settings");
        TextView secondary=findText(activity.findViewById(android.R.id.content),"Browse Recomps");
        secondary.getOnFocusChangeListener().onFocusChange(secondary,true);
        assertEquals(MainActivity.INK,secondary.getCurrentTextColor());
        secondary.getOnFocusChangeListener().onFocusChange(secondary,false);
        assertEquals(MainActivity.INK,secondary.getCurrentTextColor());
        Spinner appearance=findSpinner(activity.findViewById(android.R.id.content));assertNotNull(appearance);
        Shadows.shadowOf(Looper.getMainLooper()).idle();appearance.setSelection(1);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals("light",new ModStore(context).state.getString("appearance"));
        assertTrue(activity.isLightAppearance());assertTrue(Color.luminance(MainActivity.PAPER)>0.6);
        activity.finish();
        MainActivity reopened=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(reopened.isLightAppearance());reopened.finish();
    }
    @Test public void oldStateGainsDarkAppearanceWithoutLosingPreviousModRecords() throws Exception {
        store.state.remove("appearance");store.state.remove("emulators");
        store.mods().put(new JSONObject().put("id","previous-mod").put("title","Previous mod"));store.save();
        ModStore migrated=new ModStore(context);
        assertEquals("dark",migrated.state.getString("appearance"));
        assertEquals(0,migrated.emulators().length());assertNotNull(migrated.mod("previous-mod"));
    }
    @Test public void homeAndDashboardChoicesFocusOnEmulationNotMods() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("Home");
        View root=activity.findViewById(android.R.id.content);
        assertNull(findText(root,"Mod library"));assertNull(findText(root,"Catalog sources"));
        assertNotNull(findText(root,"Manage emulators"));assertNotNull(findText(root,"Downloads"));
        findText(root,"Customize dashboard").performClick();
        AlertDialog choices=ShadowAlertDialog.getLatestAlertDialog();Shadows.shadowOf(Looper.getMainLooper()).idle();
        ListAdapter adapter=choices.getListView().getAdapter();
        for(int i=0;i<adapter.getCount();i++){
            String value=adapter.getItem(i).toString().toLowerCase(java.util.Locale.ROOT);
            assertFalse(value.contains("mod"));assertFalse(value.contains("source"));
        }
        choices.dismiss();activity.finish();
    }
    @Test public void emulatorPickerSavesAndRemovesOnlyItsShortcut() throws Exception {
        installEmulator(false);
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Emulators");
        findText(activity.findViewById(android.R.id.content),"Add emulator").performClick();
        AlertDialog picker=ShadowAlertDialog.getLatestAlertDialog();Shadows.shadowOf(Looper.getMainLooper()).idle();
        picker.getListView().performItemClick(picker.getListView().getChildAt(0),0,0);finishWork(activity);
        assertEquals(PKG,new ModStore(context).emulators().getString(0));
        assertNotNull(findText(activity.findViewById(android.R.id.content),"Fixture emulator"));
        View tile=activity.findViewById(android.R.id.content).findViewWithTag("emulator:"+PKG);
        assertNotNull(tile);tile.performLongClick();
        AlertDialog actions=ShadowAlertDialog.getLatestAlertDialog();
        actions.getListView().performItemClick(actions.getListView().getChildAt(0),0,0);finishWork(activity);
        assertEquals(0,new ModStore(context).emulators().length());
        assertNotNull(context.getPackageManager().getPackageInfo(PKG,0));activity.finish();
    }
    @Test public void missingEmulatorCanBeManagedWithoutLaunchingIt() throws Exception {
        store.emulators().put(PKG);store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Emulators");
        View root=activity.findViewById(android.R.id.content);
        for(int i=0;i<2;i++){
            root.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
            root.layout(0,0,1920,1080);Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertNotNull(findText(root,"Not installed"));
        findText(root,"Manage").performClick();
        AlertDialog manage=ShadowAlertDialog.getLatestAlertDialog();
        manage.getListView().performItemClick(manage.getListView().getChildAt(0),0,0);
        AlertDialog actions=ShadowAlertDialog.getLatestAlertDialog();
        assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
        actions.getListView().performItemClick(actions.getListView().getChildAt(0),0,0);finishWork(activity);
        assertEquals(0,new ModStore(context).emulators().length());activity.finish();
    }
    @Test public void oldRomNavigationRedirectsWithoutRenderingOrChangingTheLibrary() throws Exception {
        JSONArray entries=new JSONArray();
        for(int i=0;i<10000;i++)entries.put(new JSONObject().put("name","Game "+i).put("uri",rom.getString("uri")));
        store.romRoots().put(new JSONObject().put("uri","content://app.modport.test/tree/root").put("roms",entries));store.save();
        String before=store.romRoots().toString();
        android.os.Bundle saved=new android.os.Bundle();saved.putString("tab","ROMs");
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup(saved).get();
        assertEquals("Home",activity.currentTab());assertNull(activity.findViewById(android.R.id.content).findViewWithTag("romGrid"));
        activity.navigate("Home");View root=activity.findViewById(android.R.id.content);
        assertNull(findText(root,"ROM collection"));assertNull(findText(root,"Browse ROMs"));
        findText(root,"Customize dashboard").performClick();
        AlertDialog choices=ShadowAlertDialog.getLatestAlertDialog();ListAdapter adapter=choices.getListView().getAdapter();
        for(int i=0;i<adapter.getCount();i++)assertFalse(adapter.getItem(i).toString().toLowerCase().contains("rom"));
        choices.dismiss();activity.navigate("Settings");assertNull(findText(activity.findViewById(android.R.id.content),"Manage ROM scans"));
        activity.navigate("ROMs");assertEquals("Emulators",activity.currentTab());
        assertEquals(before,new ModStore(context).romRoots().toString());
        assertEquals("original ROM",new String(Files.readAllBytes(file.toPath()),"UTF-8"));
        assertEquals(0,provider.openedDocuments);activity.finish();
    }
    @Test public void selectedEmulatorReceivesOriginalRomUriWithReadOnlyAccess() throws Exception {
        installEmulator(true);store.emulators().put(PKG);store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        new Emulation(activity,store).open(rom);
        AlertDialog picker=ShadowAlertDialog.getLatestAlertDialog();Shadows.shadowOf(Looper.getMainLooper()).idle();
        picker.getListView().performItemClick(picker.getListView().getChildAt(0),0,0);
        Intent launched=Shadows.shadowOf(activity).getNextStartedActivity();assertNotNull(launched);
        assertEquals(Intent.ACTION_VIEW,launched.getAction());assertEquals(PKG,launched.getPackage());
        assertEquals(Uri.parse(rom.getString("uri")),launched.getData());
        assertEquals(launched.getData(),launched.getClipData().getItemAt(0).getUri());
        assertTrue((launched.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
        assertEquals(0,launched.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        assertEquals("original ROM",new String(Files.readAllBytes(file.toPath()),"UTF-8"));
        assertEquals(0,provider.openedDocuments);assertEquals(0,provider.createdDocuments);assertEquals(0,provider.deletedDocuments);
        activity.finish();
    }
    @Test public void noSavedEmulatorUsesAndroidChooser() throws Exception {
        installEmulator(true);
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        new Emulation(activity,store).open(rom);
        Intent chooser=Shadows.shadowOf(activity).getNextStartedActivity();assertNotNull(chooser);
        assertEquals(Intent.ACTION_CHOOSER,chooser.getAction());
        Intent shared=chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertEquals(Uri.parse(rom.getString("uri")),shared.getData());
        assertEquals(0,shared.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION);activity.finish();
    }
    @Test public void unsupportedLaunchShowsAnErrorInsteadOfClaimingSuccess() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        new Emulation(activity,store).launch(rom,null);
        assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        try{new Emulation(context,store).romIntent(new JSONObject().put("uri","file:///sdcard/rom.gba"),null);fail("No file URIs");}
        catch(IOException expected){}
        activity.finish();
    }
    private void installEmulator(boolean acceptsRoms) throws Exception {
        PackageInfo pkg=new PackageInfo();pkg.packageName=PKG;pkg.versionName="1.0";
        pkg.applicationInfo=new ApplicationInfo();pkg.applicationInfo.packageName=PKG;
        pkg.applicationInfo.nonLocalizedLabel="Fixture emulator";pkg.applicationInfo.enabled=true;
        ShadowPackageManager pm=Shadows.shadowOf(context.getPackageManager());pm.installPackage(pkg);
        ResolveInfo resolve=new ResolveInfo();resolve.isDefault=true;resolve.activityInfo=new ActivityInfo();
        resolve.activityInfo.packageName=PKG;resolve.activityInfo.name=PKG+".Main";
        resolve.activityInfo.enabled=true;resolve.activityInfo.exported=true;resolve.activityInfo.applicationInfo=pkg.applicationInfo;
        pm.addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),resolve);
        if(acceptsRoms)for(String type:new String[]{"application/octet-stream","*/*"}){
            Intent open=new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(rom.getString("uri")),type);
            pm.addResolveInfoForIntent(open,resolve);pm.addResolveInfoForIntent(new Intent(open).setPackage(PKG),resolve);
        }
    }
    private void finishWork(MainActivity activity) throws Exception {
        ExecutorService executor=org.robolectric.util.ReflectionHelpers.getField(activity,"worker");
        executor.submit(()->{}).get(10,TimeUnit.SECONDS);Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    private Spinner findSpinner(View view) {
        if(view instanceof Spinner)return (Spinner)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){Spinner found=findSpinner(((ViewGroup)view).getChildAt(i));if(found!=null)return found;}
        return null;
    }
    private TextView findText(View view,String text) {
        if(view instanceof TextView&&text.contentEquals(((TextView)view).getText()))return (TextView)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){TextView found=findText(((ViewGroup)view).getChildAt(i),text);if(found!=null)return found;}
        return null;
    }
}
