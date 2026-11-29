package app.modport;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.webkit.MimeTypeMap;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Launches external emulators with read-only document access; never converts SAF URIs to file paths. */
final class Emulation {
    static final class App {
        final String name,pkg;
        App(String name,String pkg){this.name=name;this.pkg=pkg;}
    }
    private final Context context;
    private final ModStore store;
    Emulation(Context context,ModStore store){this.context=context;this.store=store;}

    static List<App> installedApps(Context context) {
        PackageManager pm=context.getPackageManager();
        List<App> apps=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(ResolveInfo resolved:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)) {
            if(resolved.activityInfo==null||resolved.activityInfo.applicationInfo==null)continue;
            String pkg=resolved.activityInfo.packageName;
            if(pkg==null||pkg.equals(context.getPackageName())||!seen.add(pkg))continue;
            apps.add(new App(resolved.activityInfo.applicationInfo.loadLabel(pm).toString(),pkg));
        }
        apps.sort(Comparator.comparing(app->app.name.toLowerCase(Locale.ROOT)));return apps;
    }
    /** Android often marks emulator apps as games; user-assigned shortcuts take priority. */
    static boolean isEmulator(String pkg,JSONArray shortcuts){
        for(int i=0;i<shortcuts.length();i++)if(pkg.equals(shortcuts.optString(i)))return true;
        String normalized=pkg.toLowerCase(Locale.ROOT);
        String[] families={"com.retroarch","org.dolphinemu.dolphinemu","org.dolphinemu.mmjr","org.mm.jr",
                "com.github.stenzek.duckstation","org.duckstation.duckstation","org.ppsspp.ppsspp","org.ppsspp.ppssppgold",
                "xyz.aethersx2.android","xyz.aethersx2.alpha","com.virtualapplications.play",
                "org.mupen64plusae.v3.fzurita","paulscode.android.mupen64plus","com.dsemu.drastic",
                "me.magnum.melonds","org.citra.citra_emu","org.azahar.azahar_emu","io.github.lime3ds.android",
                "org.vita3k.emulator","info.cemu.cemu","org.yuzu.yuzu_emu","dev.suyu.suyu_emu",
                "org.sudachi.sudachi_emu","org.ryujinx.android","com.epsxe.epsxe","com.emulator.fpse",
                "com.explusalpha.snes9xplus","com.explusalpha.gbaemu","com.explusalpha.gbcemu",
                "com.explusalpha.nesemu","com.explusalpha.md"};
        for(String family:families)if(normalized.equals(family)||normalized.startsWith(family+".")||normalized.startsWith(family+"_"))return true;
        return false;
    }
    List<App> savedApps() {
        Map<String,App> installed=new HashMap<>();
        for(App app:installedApps(context))installed.put(app.pkg,app);
        List<App> saved=new ArrayList<>();
        for(int i=0;i<store.emulators().length();i++){
            App app=installed.get(store.emulators().optString(i));if(app!=null)saved.add(app);
        }
        return saved;
    }
    void open(JSONObject rom) {
        List<App> apps=savedApps();
        if(apps.isEmpty()){launch(rom,null);return;}
        ArrayList<String> names=new ArrayList<>(),packages=new ArrayList<>();
        for(App app:apps){names.add(app.name);packages.add(app.pkg);}
        names.add("Choose another app");packages.add("");
        new AlertDialog.Builder(context).setTitle("Open "+rom.optString("name","ROM"))
                .setAdapter(AppIcons.adapter(context,names,packages,MainActivity.WHITE),(dialog,index)->
                        launch(rom,index<apps.size()?apps.get(index).pkg:null))
                .setNegativeButton("Cancel",null).show();
    }
    Intent romIntent(JSONObject rom,String pkg) throws Exception {
        Uri uri=Uri.parse(rom.getString("uri"));
        if(!"content".equals(uri.getScheme())||uri.getAuthority()==null)throw new IOException("This ROM needs a new folder scan.");
        String type=context.getContentResolver().getType(uri);
        if(type==null||type.equals("application/octet-stream")){
            String name=rom.optString("name");int dot=name.lastIndexOf('.');
            String guessed=dot<0?null:MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot+1).toLowerCase(Locale.ROOT));
            if(guessed!=null)type=guessed;
        }
        if(type==null)type="application/octet-stream";
        Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("ROM",uri));
        if(pkg!=null)intent.setPackage(pkg);
        if(context.getPackageManager().queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY).isEmpty())
            intent.setDataAndType(uri,"*/*");
        return intent;
    }
    void launch(JSONObject rom,String pkg) {
        try {
            Intent intent=romIntent(rom,pkg);
            if(context.getPackageManager().queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY).isEmpty())
                throw new IOException(pkg==null?"No installed app accepts this ROM. Add an emulator that supports opening files.":
                        "This app does not accept ROM files from Android. Open the emulator and select the ROM there.");
            context.startActivity(pkg==null?Intent.createChooser(intent,"Open ROM with"):intent);
        }catch(Exception error){
            new AlertDialog.Builder(context).setTitle("Could not open ROM").setMessage(error.getMessage())
                    .setPositiveButton("OK",null).show();
        }
    }
    void launchApp(String pkg) {
        Intent intent=context.getPackageManager().getLaunchIntentForPackage(pkg);
        try {
            if(intent==null)throw new IOException("This app is no longer installed. Remove it from your emulator list.");
            context.startActivity(intent);
        }catch(Exception error){
            new AlertDialog.Builder(context).setTitle("Could not open emulator").setMessage(error.getMessage())
                    .setPositiveButton("OK",null).show();
        }
    }
}
