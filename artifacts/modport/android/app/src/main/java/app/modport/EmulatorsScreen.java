package app.modport;

import android.app.AlertDialog;
import android.widget.LinearLayout;
import org.json.*;
import java.util.*;

/** User-selected emulator shortcuts; adding an app does not claim system/core compatibility. */
final class EmulatorsScreen {
    private final MainActivity ui;
    private final ModStore store;
    EmulatorsScreen(MainActivity ui,ModStore store){this.ui=ui;this.store=store;}
    void render(LinearLayout parent) {
        parent.addView(ui.text("PLAY",10,MainActivity.ORANGE));
        parent.addView(ui.heading("Emulators",27,MainActivity.INK));
        parent.addView(ui.text("Your installed players, one tap away.",13,MainActivity.MUTED));
        parent.addView(ui.button("Add emulator",true,this::add));
        parent.addView(ui.button("ROM collection",false,()->ui.navigate("ROMs")));
        Map<String,Emulation.App> installed=new HashMap<>();
        for(Emulation.App app:Emulation.installedApps(ui))installed.put(app.pkg,app);
        if(store.emulators().length()==0)ui.note(parent,"No emulators added","Install an emulator, then add it here.");
        for(int i=0;i<store.emulators().length();i++){
            String pkg=store.emulators().optString(i);
            Emulation.App app=installed.get(pkg);
            LinearLayout card=ui.card(parent);
            card.addView(AppIcons.row(ui,app==null?pkg:app.name,pkg,20,MainActivity.INK));
            if(app!=null)card.addView(ui.button("Open",true,()->new Emulation(ui,store).launchApp(pkg)));
            else card.addView(ui.text("App not installed",12,MainActivity.MUTED));
            card.addView(ui.button("Remove shortcut",false,()->ui.work("Removing shortcut",()->{
                JSONArray next=new JSONArray();
                for(int j=0;j<store.emulators().length();j++)if(!pkg.equals(store.emulators().optString(j)))next.put(store.emulators().optString(j));
                JSONArray previous=store.emulators();store.state.put("emulators",next);
                try{store.save();}catch(Exception e){store.state.put("emulators",previous);throw e;}
                ui.setTab("Emulators");return "";
            })));
        }
    }
    private void add() {
        ArrayList<String> names=new ArrayList<>(),packages=new ArrayList<>();
        Set<String> saved=new HashSet<>();
        for(int i=0;i<store.emulators().length();i++)saved.add(store.emulators().optString(i));
        for(Emulation.App app:Emulation.installedApps(ui))if(!saved.contains(app.pkg)){names.add(app.name);packages.add(app.pkg);}
        if(names.isEmpty()){ui.showError("No more installed apps to add.");return;}
        new AlertDialog.Builder(ui).setTitle("Choose emulator")
                .setAdapter(AppIcons.adapter(ui,names,packages,MainActivity.WHITE),(dialog,index)->ui.work("Adding emulator",()->{
                    JSONArray previous=new JSONArray(store.emulators().toString());
                    store.emulators().put(packages.get(index));
                    try{store.save();}catch(Exception e){store.state.put("emulators",previous);throw e;}
                    ui.setTab("Emulators");return "";
                })).setNegativeButton("Cancel",null).show();
    }
}
