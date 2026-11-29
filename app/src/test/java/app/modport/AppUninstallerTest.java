package app.modport;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AppUninstallerTest {
    private static final String GAME="test.statix.game", EMULATOR="test.statix.emulator";
    private Context context;
    private ModStore store;
    private MainActivity ui;
    private ActivityController<MainActivity> controller;

    @Before public void seed() throws Exception {
        context=RuntimeEnvironment.getApplication();store=new ModStore(context);
        store.state.put("catalogVersion",1).put("recomps",new JSONArray())
                .put("recompDownloads",new JSONArray()).put("emulators",new JSONArray())
                .put("recompFetchedAt",System.currentTimeMillis());store.save();
        install(GAME,"Test Game",true);install(EMULATOR,"Test Emulator",false);
    }
    private void install(String pkg,String name,boolean game){
        PackageInfo info=new PackageInfo();info.packageName=pkg;info.versionName="1.0";
        info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=pkg;
        info.applicationInfo.nonLocalizedLabel=name;info.applicationInfo.enabled=true;
        info.applicationInfo.category=game?ApplicationInfo.CATEGORY_GAME:ApplicationInfo.CATEGORY_PRODUCTIVITY;
        org.robolectric.shadows.ShadowPackageManager pm=Shadows.shadowOf(context.getPackageManager());
        pm.installPackage(info);pm.setApplicationIcon(pkg,context.getDrawable(R.drawable.ic_statix));
        ResolveInfo resolve=new ResolveInfo();resolve.activityInfo=new ActivityInfo();
        resolve.activityInfo.applicationInfo=info.applicationInfo;resolve.activityInfo.packageName=pkg;
        resolve.activityInfo.name=pkg+".Main";resolve.activityInfo.enabled=true;resolve.activityInfo.exported=true;
        pm.addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),resolve);
    }
    private void open(){controller=Robolectric.buildActivity(MainActivity.class).setup();ui=controller.get();}
    @After public void close(){if(controller!=null)controller.pause().stop().destroy();}
    private AppUninstaller helper(){return new AppUninstaller(ui,store,"");}
    private void assertSystemRequest(String pkg){
        ShadowActivity.IntentForResult request=Shadows.shadowOf(ui).getNextStartedActivityForResult();
        assertNotNull(request);assertEquals(AppUninstaller.REQUEST_CODE,request.requestCode);
        assertEquals(Intent.ACTION_DELETE,request.intent.getAction());
        assertEquals("package:"+pkg,request.intent.getDataString());
        assertTrue(request.intent.getBooleanExtra(Intent.EXTRA_RETURN_RESULT,false));
    }
    @Test public void requestsAndroidUninstallWithoutHidingTheShortcut() throws Exception {
        store.state.put("emulators",new JSONArray().put(EMULATOR));store.save();open();
        AppUninstaller uninstall=helper();uninstall.request(EMULATOR);
        assertSystemRequest(EMULATOR);assertTrue(uninstall.installed(EMULATOR));
        assertEquals(EMULATOR,store.emulators().getString(0));
        assertFalse(uninstall.reconcile());
    }
    @Test public void cancellationKeepsTheAppAndShortcut() throws Exception {
        store.state.put("emulators",new JSONArray().put(EMULATOR));store.save();open();
        AppUninstaller uninstall=helper();uninstall.request(EMULATOR);uninstall.returned(Activity.RESULT_CANCELED);
        assertTrue(uninstall.installed(EMULATOR));assertEquals(1,store.emulators().length());
        assertEquals("",uninstall.pendingPackage());
    }
    @Test public void successCodeAloneNeverRemovesAnInstalledAppEntry() throws Exception {
        store.state.put("emulators",new JSONArray().put(EMULATOR));store.save();open();
        AppUninstaller uninstall=helper();uninstall.request(EMULATOR);uninstall.returned(Activity.RESULT_OK);
        assertTrue(uninstall.installed(EMULATOR));assertEquals(1,store.emulators().length());
        assertEquals(EMULATOR,uninstall.pendingPackage());
    }
    @Test public void uninstallKeepsDownloadedApksButStopsAutomaticReinstallation() throws Exception {
        JSONObject downloaded=new JSONObject().put("package",GAME).put("downloadId",17)
                .put("autoInstall","opened").put("sha256","preserved-checksum");
        store.recompDownloads().put(downloaded);store.save();open();
        AppUninstaller uninstall=helper();uninstall.request(GAME);
        assertEquals("opened",store.recompDownloads().getJSONObject(0).getString("autoInstall"));
        Shadows.shadowOf(context.getPackageManager()).removePackage(GAME);assertTrue(uninstall.reconcile());
        assertEquals(1,store.recompDownloads().length());
        JSONObject kept=store.recompDownloads().getJSONObject(0);
        assertEquals(17,kept.getLong("downloadId"));assertEquals("preserved-checksum",kept.getString("sha256"));
        assertEquals("uninstalled",kept.getString("autoInstall"));
        assertNotSame("Old installer callbacks must not reopen a deliberately removed app",downloaded,kept);
    }
    @Test public void confirmedPackageRemovalPrunesOnlyItsEmulatorShortcut() throws Exception {
        store.state.put("emulators",new JSONArray().put(EMULATOR).put("test.keep"));store.save();open();
        AppUninstaller uninstall=helper();uninstall.request(EMULATOR);
        Shadows.shadowOf(context.getPackageManager()).removePackage(EMULATOR);
        uninstall.returned(Activity.RESULT_OK);
        assertFalse(uninstall.installed(EMULATOR));assertEquals("",uninstall.pendingPackage());
        assertEquals("[\"test.keep\"]",store.emulators().toString());
        assertEquals("[\"test.keep\"]",new ModStore(context).emulators().toString());
    }
    @Test public void mainHandlesTheUninstallerResultWithoutADataIntent() throws Exception {
        store.state.put("emulators",new JSONArray().put(EMULATOR));store.save();open();
        ui.uninstallApp(EMULATOR);assertSystemRequest(EMULATOR);
        Shadows.shadowOf(context.getPackageManager()).removePackage(EMULATOR);
        ui.onActivityResult(AppUninstaller.REQUEST_CODE,Activity.RESULT_OK,null);
        assertEquals(0,new ModStore(context).emulators().length());
    }
    @Test public void cancelledMainResultDoesNotRemoveTheInstalledGame() {
        open();ui.uninstallApp(GAME);assertSystemRequest(GAME);
        ui.onActivityResult(AppUninstaller.REQUEST_CODE,Activity.RESULT_CANCELED,null);
        assertEquals(1,ui.installedGameApps().length());
    }
    @Test public void pendingRequestCanBeReconciledAfterActivityRecreation() throws Exception {
        store.state.put("emulators",new JSONArray().put(EMULATOR));store.save();open();
        ui.uninstallApp(EMULATOR);Bundle saved=new Bundle();controller.saveInstanceState(saved);
        assertEquals(EMULATOR,saved.getString("pendingUninstall"));
        Shadows.shadowOf(context.getPackageManager()).removePackage(EMULATOR);
        controller.pause().stop().destroy();
        controller=Robolectric.buildActivity(MainActivity.class).create(saved).start().restoreInstanceState(saved).resume().visible();
        ui=controller.get();assertEquals(0,new ModStore(context).emulators().length());
    }
    @Test public void refusesMissingPackagesAndStatixItself() {
        open();AppUninstaller uninstall=helper();
        uninstall.request("test.absent");assertNull(Shadows.shadowOf(ui).getNextStartedActivityForResult());
        uninstall.request(ui.getPackageName());assertNull(Shadows.shadowOf(ui).getNextStartedActivityForResult());
        assertEquals("",uninstall.pendingPackage());
    }
    private View findText(View view,String label){
        if(view instanceof TextView&&label.contentEquals(((TextView)view).getText()))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View found=findText(((ViewGroup)view).getChildAt(i),label);if(found!=null)return found;
        }
        return null;
    }
    private void select(int index){
        AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);
        dialog.getListView().performItemClick(null,index,index);
    }
    @Test public void homeManageMenuOffersAnActualUninstall() {
        open();View manage=findText(ui.findViewById(android.R.id.content),"Manage games");assertNotNull(manage);
        manage.performClick();select(0);select(1);assertSystemRequest(GAME);
        assertEquals(1,ui.installedGameApps().length());
    }
    @Test public void emulatorManageSeparatesUninstallFromShortcutRemoval() throws Exception {
        store.state.put("emulators",new JSONArray().put(EMULATOR));store.save();open();ui.navigate("Emulators");
        View manage=findText(ui.findViewById(android.R.id.content),"Manage");assertNotNull(manage);
        manage.performClick();select(0);
        assertEquals("Remove shortcut",ShadowAlertDialog.getLatestAlertDialog().getListView().getAdapter().getItem(0));
        assertEquals("Uninstall app",ShadowAlertDialog.getLatestAlertDialog().getListView().getAdapter().getItem(1));
        select(1);assertSystemRequest(EMULATOR);assertEquals(1,new ModStore(context).emulators().length());
    }
}
