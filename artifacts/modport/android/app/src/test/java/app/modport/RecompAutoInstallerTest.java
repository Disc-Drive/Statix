package app.modport;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Looper;
import android.provider.Settings;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class RecompAutoInstallerTest {
    Context context;
    ModStore store;
    RecompDownloads downloads;
    RecompAutoInstaller coordinator;
    FakeHost host;
    DownloadManager manager;
    static class FakeHost implements RecompAutoInstaller.Host {
        boolean available=true,allowed=true,defer;
        int verifications,permissions,installs;
        String failure;
        RecompAutoInstaller.Verified pending;
        final List<String> errors=new ArrayList<>();
        public boolean ready(){return available;}
        public boolean canInstall(){return allowed;}
        public void verify(JSONObject record,RecompAutoInstaller.Verified callback){
            verifications++;if(defer)pending=callback;else callback.finished(Uri.parse("content://downloads/verified/1"),failure);
        }
        public void permission(){permissions++;}
        public void install(Uri uri){installs++;}
        public void error(String error){errors.add(error);}
        void finish(){RecompAutoInstaller.Verified next=pending;pending=null;next.finished(Uri.parse("content://downloads/verified/1"),failure);}
    }
    @Before public void setup() throws Exception {
        context=RuntimeEnvironment.getApplication();
        new File(context.getFilesDir(),"modport.json").delete();
        new File(context.getFilesDir(),"modport.json.bak").delete();
        store=new ModStore(context);downloads=new RecompDownloads(context,store);
        manager=(DownloadManager)context.getSystemService(Context.DOWNLOAD_SERVICE);
        host=new FakeHost();coordinator=new RecompAutoInstaller(context,store,downloads,host,false);
    }
    @After public void close(){coordinator.close();}
    JSONObject queue(int number,boolean completed) throws Exception {
        String hash=String.format(java.util.Locale.ROOT,"%064x",number);
        JSONObject entry=new JSONObject().put("id","release"+number).put("name","Game "+number)
                .put("repo","author/game").put("url","https://github.com/author/game/releases/download/v1/game.apk")
                .put("sha256",hash).put("version","v1").put("package","com.example.game").put("size",100);
        downloads.enqueue(entry);
        JSONObject record=store.recompDownloads().getJSONObject(store.recompDownloads().length()-1);
        DownloadManager.Request request=Shadows.shadowOf(manager).getRequest(record.getLong("downloadId"));
        Shadows.shadowOf(request).setStatus(completed?DownloadManager.STATUS_SUCCESSFUL:DownloadManager.STATUS_RUNNING);
        return record;
    }
    @Test public void completedDownloadVerifiesAndOpensOnceWithoutNotificationTap() throws Exception {
        JSONObject record=queue(1,true);coordinator.resume();coordinator.checkNow();
        assertEquals(1,host.verifications);assertEquals(1,host.installs);
        assertEquals("opened",record.getString("autoInstall"));
        coordinator.resume();coordinator.checkNow();assertEquals(1,host.installs);
        coordinator.close();
        ModStore reopened=new ModStore(context);
        coordinator=new RecompAutoInstaller(context,reopened,new RecompDownloads(context,reopened),host,false);
        coordinator.resume();coordinator.checkNow();assertEquals(1,host.installs);
    }
    @Test public void backgroundCompletionWaitsForForegroundAndAnAvailableScreen() throws Exception {
        queue(2,true);coordinator.checkNow();assertEquals(0,host.verifications);
        host.available=false;coordinator.resume();coordinator.checkNow();assertEquals(0,host.verifications);
        host.available=true;coordinator.checkNow();assertEquals(1,host.installs);
    }
    @Test public void backgroundedVerificationDefersAndRechecksBeforeOpening() throws Exception {
        JSONObject record=queue(3,true);host.defer=true;coordinator.resume();coordinator.checkNow();
        coordinator.pause();host.finish();
        assertEquals("ready",record.getString("autoInstall"));assertEquals(0,host.installs);
        host.defer=false;coordinator.resume();coordinator.checkNow();
        assertEquals(2,host.verifications);assertEquals(1,host.installs);
    }
    @Test public void permissionApprovalResumesTheSameVerifiedDownload() throws Exception {
        JSONObject record=queue(4,true);host.allowed=false;coordinator.resume();coordinator.checkNow();
        assertEquals(1,host.permissions);assertEquals(0,host.installs);
        assertEquals("awaitingPermission",record.getString("autoInstall"));
        host.allowed=true;coordinator.resume();coordinator.checkNow();
        assertEquals(2,host.verifications);assertEquals(1,host.installs);
    }
    @Test public void deniedPermissionDoesNotLoopOrPromptForEveryQueuedApk() throws Exception {
        JSONObject record=queue(5,true);queue(6,true);host.allowed=false;
        coordinator.resume();coordinator.checkNow();coordinator.resume();coordinator.checkNow();
        assertEquals("permissionNeeded",record.getString("autoInstall"));
        coordinator.resume();coordinator.checkNow();coordinator.checkNow();
        assertEquals(1,host.permissions);assertEquals(0,host.installs);
        coordinator.request(record);coordinator.checkNow();assertEquals(2,host.permissions);
    }
    @Test public void oldDownloadsStayManualUntilTheUserRequestsInstallation() throws Exception {
        JSONObject record=queue(7,true);record.remove("autoInstall");store.save();
        coordinator.resume();coordinator.checkNow();assertEquals(0,host.verifications);
        coordinator.request(record);coordinator.checkNow();assertEquals(1,host.installs);
    }
    @Test public void failedVerificationNeverOpensPermissionOrInstallerAndAllowsExplicitRetry() throws Exception {
        JSONObject record=queue(8,true);host.failure="Checksum mismatch";
        coordinator.resume();coordinator.checkNow();
        assertEquals("failed",record.getString("autoInstall"));assertEquals(0,host.permissions);assertEquals(0,host.installs);
        assertTrue(host.errors.contains("Checksum mismatch"));
        coordinator.checkNow();assertEquals(1,host.verifications);
        host.failure=null;coordinator.request(record);coordinator.checkNow();assertEquals(1,host.installs);
    }
    @Test public void broadcastHintCannotOpenAnUnfinishedDownload() throws Exception {
        JSONObject record=queue(9,false);coordinator.resume();
        BroadcastReceiver receiver=org.robolectric.util.ReflectionHelpers.getField(coordinator,"receiver");
        receiver.onReceive(context,new Intent(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
                .putExtra(DownloadManager.EXTRA_DOWNLOAD_ID,record.getLong("downloadId")));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(350));
        assertEquals(0,host.verifications);assertEquals(0,host.installs);
    }
    @Test public void completedApksAreHandedOffOneAtATime() throws Exception {
        JSONObject first=queue(10,true),second=queue(11,true);
        coordinator.resume();coordinator.checkNow();
        assertEquals("opened",first.getString("autoInstall"));assertEquals("pending",second.getString("autoInstall"));
        assertEquals(1,host.installs);coordinator.resume();coordinator.checkNow();assertEquals(2,host.installs);
    }
    @Test public void permissionRoundTripSurvivesActivityRecreation() throws Exception {
        queue(12,true);host.allowed=false;coordinator.resume();coordinator.checkNow();coordinator.close();
        ModStore reopened=new ModStore(context);host.allowed=true;
        coordinator=new RecompAutoInstaller(context,reopened,new RecompDownloads(context,reopened),host,false);
        coordinator.resume();coordinator.checkNow();assertEquals(1,host.installs);
    }
    @Test public void androidHandoffUsesPackagePermissionScreenAndReadOnlyApkIntent() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        RecompAutoInstaller.Host android=RecompAutoInstaller.androidHost(activity,new RecompDownloads(activity,store));
        android.permission();
        Intent permission=Shadows.shadowOf(activity).getNextStartedActivity();
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,permission.getAction());
        assertEquals("package:app.modport",permission.getDataString());
        Uri uri=Uri.parse("content://downloads/all_downloads/42");android.install(uri);
        Intent install=Shadows.shadowOf(activity).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW,install.getAction());assertEquals("application/vnd.android.package-archive",install.getType());
        assertEquals(uri,install.getData());assertEquals(uri,install.getClipData().getItemAt(0).getUri());
        assertTrue((install.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
        assertEquals(0,install.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION);activity.finish();
    }
    @Test public void androidVerifierReportsRealChecksumFailureBeforeHandoff() throws Exception {
        JSONObject record=queue(13,true);
        Files.write(new File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS),
                record.getString("sha256")+".apk").toPath(),"wrong APK bytes".getBytes("UTF-8"));
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        final String[] failure={null};
        RecompAutoInstaller.androidHost(activity,new RecompDownloads(activity,store)).verify(record,(uri,error)->failure[0]=error);
        ExecutorService worker=org.robolectric.util.ReflectionHelpers.getField(activity,"worker");
        worker.submit(()->{}).get(10,TimeUnit.SECONDS);Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(failure[0]);assertTrue(failure[0].contains("Checksum mismatch"));
        assertNull(Shadows.shadowOf(activity).getNextStartedActivity());activity.finish();
    }
}
