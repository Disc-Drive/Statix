package app.modport;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.*;
import org.json.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** User-selected home sections, backed by live on-device state. */
final class DashboardScreen {
    static final String[] KEYS={"roms","games","mods","sources","quickActions","recomps"};
    static final String[] LABELS={"ROM collection","Installed games","Mod library","Catalog sources","Quick actions","Recomps & ports"};
    private final MainActivity ui;
    private final ModStore store;
    DashboardScreen(MainActivity ui,ModStore store) {this.ui=ui;this.store=store;}

    void render(LinearLayout parent) {
        parent.addView(ui.heading("Your game shelf",28,MainActivity.INK));
        parent.addView(ui.text("PORTS · ROMS · MODS",10,MainActivity.MUTED));
        parent.addView(ui.button("Customize dashboard",true,this::customize));
        int widthDp=(int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);
        if(store.featureVisible("recomps")) {
            LinearLayout feature=ui.card(parent);feature.setOrientation(LinearLayout.HORIZONTAL);
            feature.setGravity(Gravity.CENTER_VERTICAL);feature.setBackground(ui.rounded(MainActivity.DEEP,15));
            JSONObject featured=store.recomps().optJSONObject(0);
            ImageView art=new ImageView(ui);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.setBackground(ui.rounded(MainActivity.LINE,9));art.setClipToOutline(true);
            int coverWidth=ui.dpSize(widthDp<520?82:104);
            int coverHeight=ui.dpSize(widthDp<520?116:136);
            feature.addView(art,new LinearLayout.LayoutParams(coverWidth,coverHeight));
            LinearLayout featureInfo=ui.column();featureInfo.setPadding(ui.dpSize(12),0,0,0);
            feature.addView(featureInfo,new LinearLayout.LayoutParams(0,-2,1));
            featureInfo.addView(ui.text("RECOMPS & PORTS",10,MainActivity.LIME));
            if(featured!=null) {
                Artwork.bind(art,featured,"cover");
                featureInfo.addView(AppIcons.row(ui,featured.optString("name"),featured.optString("package"),17,MainActivity.WHITE));
                featureInfo.addView(ui.text(featured.optString("platform")+" · "+featured.optString("type"),12,MainActivity.WHITE));
            } else {
                art.setScaleType(ImageView.ScaleType.FIT_CENTER);
                art.setImageDrawable(ui.getApplicationInfo().loadIcon(ui.getPackageManager()));
                featureInfo.addView(ui.heading("Browse native game builds",18,MainActivity.WHITE));
                featureInfo.addView(ui.text("Explore releases in Recompa.",12,MainActivity.WHITE));
            }
            featureInfo.addView(ui.button("Browse catalog",true,()->ui.navigate("Recomps")));
        }
        int shown=0;
        LinearLayout grid=ui.column();parent.addView(grid);
        ArrayList<LinearLayout> rows=new ArrayList<>();
        int columns=widthDp>=900?3:widthDp>=600?2:1;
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
            LinearLayout c=sectionCard();c.addView(ui.heading("ROM collection",18,MainActivity.INK));
            c.addView(ui.text(files+" files · "+archives+" archives · "+store.romRoots().length()+" folders",14,MainActivity.MUTED));
            c.addView(ui.button("Scan & browse ROMs",true,()->ui.navigate("ROMs")));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(store.featureVisible("games")) {
            shown++;LinearLayout c=sectionCard();
            c.addView(ui.heading("Installed games",18,MainActivity.INK));
            c.addView(ui.text(ui.gameCount()+" games installed",14,MainActivity.MUTED));
            c.addView(ui.button("View installed games",false,()->ui.navigate("Games")));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(store.featureVisible("mods")) {
            shown++;int packages=0;
            for(int i=0;i<store.mods().length();i++) if(store.mods().optJSONObject(i).has("archive"))packages++;
            LinearLayout c=sectionCard();c.addView(ui.heading("Mod library",18,MainActivity.INK));
            c.addView(ui.text(packages+" downloaded packages · "+store.installs().length()+" installation records",14,MainActivity.MUTED));
            c.addView(ui.button("Manage mod library",false,()->ui.navigate("Library")));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(store.featureVisible("sources")) {
            shown++;LinearLayout c=sectionCard();c.addView(ui.heading("Catalog sources",18,MainActivity.INK));
            c.addView(ui.text(store.sources().length()+" sources · "+store.mods().length()+" cached mod listings",14,MainActivity.MUTED));
            c.addView(ui.button("Browse mods & themes",false,()->ui.navigate("Browse")));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(store.featureVisible("quickActions")) {
            shown++;LinearLayout c=sectionCard();c.addView(ui.heading("Quick actions",18,MainActivity.INK));
            c.addView(ui.button("Choose ROM folder",true,ui::pickRomFolder));
            c.addView(ui.button("Import a mod ZIP",false,ui::pickZip));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(store.featureVisible("recomps"))shown++;
        if(shown==0)ui.note(parent,"Your dashboard is clear","Use Customize dashboard to add a section.");
    }
    private void addGridCard(LinearLayout grid,ArrayList<LinearLayout> rows,LinearLayout card,int index,int columns) {
        if(index%columns==0) {
            LinearLayout row=ui.row();row.setGravity(Gravity.TOP);grid.addView(row);rows.add(row);
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMargins(ui.dpSize(3),ui.dpSize(3),ui.dpSize(3),ui.dpSize(3));
        rows.get(index/columns).addView(card,lp);
    }
    private LinearLayout sectionCard() {
        LinearLayout card=ui.column();card.setPadding(ui.dpSize(14),ui.dpSize(10),ui.dpSize(14),ui.dpSize(11));
        card.setBackground(ui.rounded(MainActivity.SURFACE,13));return card;
    }
    void customize() {
        boolean[] selected=new boolean[KEYS.length];
        for(int i=0;i<KEYS.length;i++)selected[i]=store.featureVisible(KEYS[i]);
        new AlertDialog.Builder(ui).setTitle("Dashboard features")
                .setMultiChoiceItems(LABELS,selected,(dialog,which,checked)->selected[which]=checked)
                .setNegativeButton("Cancel",null)
                .setNeutralButton("Show all",(d,w)->{boolean[] all=new boolean[KEYS.length];java.util.Arrays.fill(all,true);save(all);})
                .setPositiveButton("Save",(d,w)->save(selected)).show();
    }
    private void save(boolean[] values) {
        ui.work("Saving dashboard",()->{
            JSONObject next=new JSONObject();
            for(int i=0;i<KEYS.length;i++)next.put(KEYS[i],values[i]);
            JSONObject previous=store.dashboard();
            store.state.put("dashboard",next);
            try{store.save();}catch(Exception error){store.state.put("dashboard",previous);throw error;}
            ui.setTab("Home");return "";
        });
    }
}
