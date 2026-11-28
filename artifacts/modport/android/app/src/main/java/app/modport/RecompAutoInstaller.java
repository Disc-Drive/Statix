package app.modport;

import android.app.DownloadManager;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import org.json.*;

/** Foreground-only, verified, once-per-download handoff to Android's installer. */
final class RecompAutoInstaller {
    interface Verified {void finished(Uri uri,String error);}
    interface Host {
        boolean ready();
        boolean canInstall();
        void verify(JSONObject record,Verified callback);
        void permission() throws Exception;
        void install(Uri uri) throws Exception;
        void error(String message);
    }
    private final Context context;
    private final ModStore store;
    private final RecompDownloads downloads;
    private final Host host;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean resumed,checking,closed,registered;
    private final Runnable poll=new Runnable(){
        public void run(){checkNow();if(resumed&&!closed)handler.postDelayed(this,1200);}
    };
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context ctx,Intent intent){
            if(DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())&&
                    find(intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID,-1))!=null)signal();
        }
    };
    RecompAutoInstaller(MainActivity ui,ModStore store) {
        this(ui,store,new RecompDownloads(ui,store),null,true);
    }
    RecompAutoInstaller(Context context,ModStore store,RecompDownloads downloads,Host host,boolean watch) {
        this.context=context;this.store=store;this.downloads=downloads;
        this.host=host==null?androidHost((MainActivity)context,downloads):host;
        if(watch){
            IntentFilter filter=new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            // DownloadProvider may run under a privileged UID other than the system UID.
            // The broadcast is only a hint: tracked ID, actual status, hash and APK identity are checked.
            if(Build.VERSION.SDK_INT>=33)context.registerReceiver(receiver,filter,Context.RECEIVER_EXPORTED);
            else context.registerReceiver(receiver,filter);
            registered=true;
        }
    }
    static Host androidHost(MainActivity ui,RecompDownloads downloads) {
        return new Host(){
            public boolean ready(){return !ui.isWorking()&&!ui.isFinishing()&&!ui.isDestroyed()&&ui.hasWindowFocus();}
            public boolean canInstall(){return ui.getPackageManager().canRequestPackageInstalls();}
            public void verify(JSONObject record,Verified callback) {
                final Uri[] uri={null};final String[] error={null};
                ui.work("Checking download",()->{
                    try{uri[0]=downloads.verify(record);}
                    catch(Exception e){error[0]=e.getMessage()==null?"Could not verify this APK.":e.getMessage();}
                    return "";
                },()->callback.finished(uri[0],error[0]));
            }
            public void permission(){
                ui.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+ui.getPackageName())));
            }
            public void install(Uri uri){
                Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("Verified APK",uri));
                ui.startActivity(intent);
            }
            public void error(String message){ui.showError(message);}
        };
    }
    void resume(){if(!closed){resumed=true;signal();}}
    void pause(){resumed=false;handler.removeCallbacks(poll);}
    void close(){
        closed=true;pause();
        if(registered){context.unregisterReceiver(receiver);registered=false;}
    }
    void signal(){
        if(resumed&&!closed){handler.removeCallbacks(poll);handler.postDelayed(poll,300);}
    }
    void request(JSONObject candidate){
        JSONObject record=find(candidate.optLong("downloadId",-1));
        if(record==null){host.error("This download is no longer available.");return;}
        if(checking)return;
        try{
            if(downloads.status(record).code!=DownloadManager.STATUS_SUCCESSFUL)throw new Exception("This APK has not finished downloading.");
            mark(record,"pending",null,false);signal();
        }catch(Exception e){host.error(e.getMessage());}
    }
    void checkNow(){
        if(closed||!resumed||checking||!host.ready())return;
        try{
            // A permission round-trip takes priority over another completed download.
            for(int i=0;i<store.recompDownloads().length();i++){
                JSONObject record=store.recompDownloads().getJSONObject(i);
                if(!"awaitingPermission".equals(record.optString("autoInstall")))continue;
                if(!host.canInstall()){mark(record,"permissionNeeded",null,true);return;}
                verify(record);return;
            }
            if(!host.canInstall()&&store.state.optBoolean("installPermissionDeclined"))return;
            for(int i=0;i<store.recompDownloads().length();i++){
                JSONObject record=store.recompDownloads().getJSONObject(i);
                String state=record.optString("autoInstall");
                if(("pending".equals(state)||"ready".equals(state))&&
                        downloads.status(record).code==DownloadManager.STATUS_SUCCESSFUL){verify(record);return;}
            }
        }catch(Exception e){host.error("Could not prepare installation: "+e.getMessage());}
    }
    private void verify(JSONObject record){
        checking=true;
        try{host.verify(record,(uri,error)->{
            checking=false;
            if(closed||find(record.optLong("downloadId",-1))!=record)return;
            try{
                if(error!=null||uri==null){
                    mark(record,"failed",error==null?"APK verification failed.":error,null);
                    host.error(error==null?"APK verification failed.":error);return;
                }
                if(!resumed){mark(record,"ready",null,null);return;}
                if(!host.canInstall()){
                    mark(record,"awaitingPermission",null,false);
                    pause();
                    try{host.permission();}
                    catch(Exception e){resumed=true;mark(record,"permissionNeeded",e.getMessage(),true);host.error("Could not open install permissions: "+e.getMessage());signal();}
                }else{
                    // Persist before handing off: cancelling Android's installer must not reopen it.
                    mark(record,"opened",null,false);pause();
                    try{host.install(uri);}
                    catch(Exception e){resumed=true;mark(record,"failed",e.getMessage(),null);host.error("Could not open Android's installer: "+e.getMessage());signal();}
                }
            }catch(Exception e){host.error("Could not save installation state: "+e.getMessage());pause();}
        });}catch(RuntimeException error){
            checking=false;
            try{mark(record,"failed",error.getMessage(),null);}
            catch(Exception saveError){host.error("Could not save installation state: "+saveError.getMessage());pause();return;}
            host.error("Could not verify this APK: "+error.getMessage());
        }
    }
    private JSONObject find(long id){
        if(id<0)return null;
        for(int i=0;i<store.recompDownloads().length();i++){
            JSONObject record=store.recompDownloads().optJSONObject(i);
            if(record!=null&&record.optLong("downloadId",-1)==id)return record;
        }
        return null;
    }
    private void mark(JSONObject record,String next,String error,Boolean declined) throws Exception {
        Object previous=record.opt("autoInstall"),previousError=record.opt("installError"),previousDeclined=store.state.opt("installPermissionDeclined");
        record.put("autoInstall",next);
        if(error==null)record.remove("installError");else record.put("installError",error);
        if(declined!=null)store.state.put("installPermissionDeclined",declined);
        try{store.save();}
        catch(Exception failure){
            restore(record,"autoInstall",previous);restore(record,"installError",previousError);
            restore(store.state,"installPermissionDeclined",previousDeclined);throw failure;
        }
    }
    private static void restore(JSONObject object,String key,Object value) throws JSONException {
        if(value==null)object.remove(key);else object.put(key,value);
    }
}
