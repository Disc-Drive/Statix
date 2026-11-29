package app.modport;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import org.json.JSONArray;

/** Android owns confirmation and removal; package state determines the outcome. */
final class AppUninstaller {
    static final int REQUEST_CODE=40;
    private final MainActivity ui;
    private final ModStore store;
    private String pending;

    AppUninstaller(MainActivity ui,ModStore store,String pending){
        this.ui=ui;this.store=store;this.pending=pending==null?"":pending;
    }
    String pendingPackage(){return pending;}
    boolean installed(String pkg){
        try{ui.getPackageManager().getPackageInfo(pkg,0);return true;}
        catch(PackageManager.NameNotFoundException absent){return false;}
    }
    void request(String pkg){
        if(pkg==null||pkg.isEmpty()||pkg.equals(ui.getPackageName())){
            ui.showError("Choose a game or emulator to uninstall.");return;
        }
        try{
            if(!pending.isEmpty()){
                ui.showError("Finish the current uninstall first.");return;
            }
            if(!installed(pkg)){
                ui.refreshGameLibrary();ui.showError("This app is no longer installed.");return;
            }
            Intent intent=new Intent(Intent.ACTION_DELETE,Uri.fromParts("package",pkg,null));
            intent.putExtra(Intent.EXTRA_RETURN_RESULT,true);
            pending=pkg;
            try{ui.startActivityForResult(intent,REQUEST_CODE);}
            catch(Exception error){pending="";throw error;}
        }catch(Exception error){ui.showError("Could not open Android's uninstaller. "+error.getMessage());}
    }
    boolean reconcile(){
        if(pending.isEmpty())return false;
        try{
            if(installed(pending))return false;
            JSONArray previous=store.emulators(),next=new JSONArray();
            for(int i=0;i<previous.length();i++)
                if(!pending.equals(previous.optString(i)))next.put(previous.optString(i));
            JSONArray previousDownloads=store.recompDownloads();
            JSONArray nextDownloads=new JSONArray(previousDownloads.toString());
            boolean downloadsChanged=false;
            for(int i=0;i<nextDownloads.length();i++){
                org.json.JSONObject record=nextDownloads.getJSONObject(i);
                if(pending.equals(record.optString("package"))&&!"uninstalled".equals(record.optString("autoInstall"))){
                    record.put("autoInstall","uninstalled");downloadsChanged=true;
                }
            }
            if(next.length()!=previous.length()||downloadsChanged){
                if(next.length()!=previous.length())store.state.put("emulators",next);
                // Replacing records also invalidates any in-flight installer callback
                // for a deliberately uninstalled app. APK files and receipts remain.
                if(downloadsChanged)store.state.put("recompDownloads",nextDownloads);
                try{store.save();}
                catch(Exception error){
                    store.state.put("emulators",previous).put("recompDownloads",previousDownloads);throw error;
                }
            }
            pending="";return true;
        }catch(Exception error){
            ui.showError("Could not refresh the app list. "+error.getMessage());return false;
        }
    }
    void returned(int result){
        boolean removed=reconcile();
        if(!removed&&result!=Activity.RESULT_OK)pending="";
    }
}
