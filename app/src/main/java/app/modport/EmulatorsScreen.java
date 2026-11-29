package app.modport;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

/** User-selected emulator shortcuts; adding an app does not claim system/core compatibility. */
final class EmulatorsScreen {
    private final MainActivity ui;
    private final ModStore store;
    EmulatorsScreen(MainActivity ui,ModStore store){this.ui=ui;this.store=store;}
    void render(LinearLayout parent) {
        LinearLayout header=ui.row();
        header.addView(ui.heading("Emulators",27,MainActivity.INK),new LinearLayout.LayoutParams(0,-2,1));
        header.addView(ui.button("Add emulator",true,this::add));parent.addView(header);
        Map<String,Emulation.App> installed=new HashMap<>();
        for(Emulation.App app:Emulation.installedApps(ui))installed.put(app.pkg,app);
        if(store.emulators().length()==0){ui.note(parent,"No emulators added","Install an emulator, then add it here.");return;}
        LinearLayout controls=ui.row();
        controls.addView(ui.text(store.emulators().length()+" shortcuts",13,MainActivity.MUTED),new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(ui.button("Manage",false,()->manage(installed)));parent.addView(controls);
        ArrayList<HorizontalGameShelf.Item> items=new ArrayList<>();
        for(int i=0;i<store.emulators().length();i++){
            String pkg=store.emulators().optString(i);
            Emulation.App app=installed.get(pkg);
            String name=app==null?pkg:app.name;
            items.add(new HorizontalGameShelf.Item(pkg,name,pkg,app==null?"Not installed":"",null));
        }
        HorizontalGameShelf shelf=new HorizontalGameShelf(ui,false,items,null,item->{
            if(installed.containsKey(item.pkg))new Emulation(ui,store).launchApp(item.pkg);
            else options(item.pkg,item.name);
        });
        shelf.setTag("emulatorShelf");shelf.setItemTagPrefix("emulator:");
        shelf.setSecondaryAction(item->options(item.pkg,item.name));
        parent.addView(shelf,new LinearLayout.LayoutParams(-1,ui.dpSize(222)));
    }
    private void manage(Map<String,Emulation.App> installed){
        ArrayList<String> names=new ArrayList<>(),packages=new ArrayList<>();
        for(int i=0;i<store.emulators().length();i++){
            String pkg=store.emulators().optString(i);Emulation.App app=installed.get(pkg);
            packages.add(pkg);names.add(app==null?pkg+" · Not installed":app.name);
        }
        new AlertDialog.Builder(ui).setTitle("Manage emulators")
                .setAdapter(AppIcons.adapter(ui,names,packages,MainActivity.WHITE),(dialog,index)->options(packages.get(index),names.get(index)))
                .setNegativeButton("Cancel",null).show();
    }
    private void options(String pkg,String name){
        boolean installed=ui.installedPackages().contains(pkg);
        new AlertDialog.Builder(ui).setTitle(name).setItems(
                installed?new String[]{"Remove shortcut","Uninstall app"}:new String[]{"Remove shortcut"},
                (dialog,index)->{if(index==0)remove(pkg);else ui.uninstallApp(pkg);})
                .setNegativeButton("Cancel",null).show();
    }
    private void remove(String pkg){
        ui.work("Removing shortcut",()->{
            JSONArray next=new JSONArray();
            for(int j=0;j<store.emulators().length();j++)if(!pkg.equals(store.emulators().optString(j)))next.put(store.emulators().optString(j));
            JSONArray previous=store.emulators();store.state.put("emulators",next);
            try{store.save();}catch(Exception e){store.state.put("emulators",previous);throw e;}
            ui.setTab("Emulators");return "";
        });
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
