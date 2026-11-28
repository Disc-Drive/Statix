package app.modport;

import android.app.AlertDialog;
import android.widget.*;
import org.json.*;
import java.util.HashSet;
import java.util.Set;

/** User-selected home sections, backed by live on-device state. */
final class DashboardScreen {
    static final String[] KEYS={"roms","games","mods","sources","quickActions"};
    static final String[] LABELS={"ROM collection","Installed games","Mod library","Catalog sources","Quick actions"};
    private final MainActivity ui;
    private final ModStore store;
    DashboardScreen(MainActivity ui,ModStore store) {this.ui=ui;this.store=store;}

    void render(LinearLayout parent) {
        parent.addView(ui.heading("Your handheld dashboard",28,MainActivity.NAVY));
        parent.addView(ui.text("Choose what belongs on your home screen.",14,MainActivity.MUTED));
        parent.addView(ui.button("Customize dashboard",true,this::customize));
        int shown=0;
        if(store.featureVisible("roms")) {
            shown++;int files=0,archives=0;Set<String> seen=new HashSet<>();
            for(int i=0;i<store.romRoots().length();i++) {
                JSONObject root=store.romRoots().optJSONObject(i);
                JSONArray roms=root.optJSONArray("roms");
                for(int j=0;j<roms.length();j++) {
                    JSONObject rom=roms.optJSONObject(j);
                    if(!seen.add(RomScanner.identity(rom.optString("uri"))))continue;
                    files++;if(rom.optBoolean("archive"))archives++;
                }
            }
            LinearLayout c=ui.card(parent);c.addView(ui.heading("ROM collection",21,MainActivity.NAVY));
            c.addView(ui.text(files+" detected files · "+archives+" uninspected archives\n"+store.romRoots().length()+" saved scan folders",14,MainActivity.MUTED));
            c.addView(ui.button("Scan & browse ROMs",true,()->ui.navigate("ROMs")));
        }
        if(store.featureVisible("games")) {
            shown++;LinearLayout c=ui.card(parent);
            c.addView(ui.heading("Installed games",21,MainActivity.NAVY));
            c.addView(ui.text(ui.gameCount()+" apps declare Android’s game category. Other titles may appear under Show all apps.",14,MainActivity.MUTED));
            c.addView(ui.button("View installed games",false,()->ui.navigate("Games")));
        }
        if(store.featureVisible("mods")) {
            shown++;int packages=0;
            for(int i=0;i<store.mods().length();i++) if(store.mods().optJSONObject(i).has("archive"))packages++;
            LinearLayout c=ui.card(parent);c.addView(ui.heading("Mod library",21,MainActivity.NAVY));
            c.addView(ui.text(packages+" downloaded packages · "+store.installs().length()+" installation records",14,MainActivity.MUTED));
            c.addView(ui.button("Manage mod library",false,()->ui.navigate("Library")));
        }
        if(store.featureVisible("sources")) {
            shown++;LinearLayout c=ui.card(parent);c.addView(ui.heading("Catalog sources",21,MainActivity.NAVY));
            c.addView(ui.text(store.sources().length()+" sources · "+store.mods().length()+" cached mod listings",14,MainActivity.MUTED));
            c.addView(ui.button("Browse mods & themes",false,()->ui.navigate("Browse")));
        }
        if(store.featureVisible("quickActions")) {
            shown++;LinearLayout c=ui.card(parent);c.addView(ui.heading("Quick actions",21,MainActivity.NAVY));
            c.addView(ui.button("Choose ROM folder",true,ui::pickRomFolder));
            c.addView(ui.button("Import a mod ZIP",false,ui::pickZip));
        }
        if(shown==0)ui.note(parent,"Your dashboard is clear","All sections are hidden. Use Customize dashboard to show them again. Your ROM scans, mods, and navigation are unchanged.");
    }
    void customize() {
        boolean[] selected=new boolean[KEYS.length];
        for(int i=0;i<KEYS.length;i++)selected[i]=store.featureVisible(KEYS[i]);
        new AlertDialog.Builder(ui).setTitle("Dashboard features")
                .setMultiChoiceItems(LABELS,selected,(dialog,which,checked)->selected[which]=checked)
                .setNegativeButton("Cancel",null)
                .setNeutralButton("Show all",(d,w)->save(new boolean[]{true,true,true,true,true}))
                .setPositiveButton("Save",(d,w)->save(selected)).show();
    }
    private void save(boolean[] values) {
        ui.work("Saving dashboard",()->{
            JSONObject next=new JSONObject();
            for(int i=0;i<KEYS.length;i++)next.put(KEYS[i],values[i]);
            JSONObject previous=store.dashboard();
            store.state.put("dashboard",next);
            try{store.save();}catch(Exception error){store.state.put("dashboard",previous);throw error;}
            ui.setTab("Home");return "Dashboard choices saved. Hidden features remain available through navigation.";
        });
    }
}
