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
    static final String[] KEYS={"roms","games","emulators","quickActions","recomps"};
    static final String[] LABELS={"ROM collection","Installed games","Emulators","Quick actions","Recomps"};
    private final MainActivity ui;
    private final ModStore store;
    DashboardScreen(MainActivity ui,ModStore store) {this.ui=ui;this.store=store;}

    void render(LinearLayout parent) {
        int widthDp=(int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);
        LinearLayout masthead=ui.row();
        LinearLayout intro=ui.column();
        intro.addView(ui.heading("Game shelf",widthDp>=600?27:25,MainActivity.INK));
        masthead.addView(intro,new LinearLayout.LayoutParams(0,-2,1));
        Button customize=ui.button("Customize dashboard",false,this::customize);
        customize.setContentDescription("Customize dashboard sections");
        masthead.addView(customize);parent.addView(masthead);
        if(store.featureVisible("recomps")) {
            LinearLayout feature=ui.card(parent);feature.setOrientation(LinearLayout.HORIZONTAL);
            feature.setGravity(Gravity.CENTER_VERTICAL);feature.setBackground(ui.rounded(MainActivity.DEEP,14));
            JSONObject featured=store.recomps().optJSONObject(0);
            ImageView art=new ImageView(ui);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.setBackground(ui.rounded(MainActivity.LINE,9));art.setClipToOutline(true);
            int coverWidth=ui.dpSize(widthDp<520?76:106);
            int coverHeight=ui.dpSize(widthDp<520?112:136);
            feature.addView(art,new LinearLayout.LayoutParams(coverWidth,coverHeight));
            LinearLayout featureInfo=ui.column();featureInfo.setPadding(ui.dpSize(12),0,0,0);
            feature.addView(featureInfo,new LinearLayout.LayoutParams(0,-2,1));
            featureInfo.addView(ui.text("FEATURED",10,MainActivity.ORANGE));
            if(featured!=null) {
                Artwork.bind(art,featured,"cover");
                featureInfo.addView(AppIcons.row(ui,featured.optString("name"),featured.optString("package"),
                        widthDp>=600?19:17,MainActivity.WHITE));
                featureInfo.addView(ui.text(featured.optString("platform")+" · "+featured.optString("type"),12,android.graphics.Color.rgb(173,185,191)));
            } else {
                art.setBackground(ui.rounded(MainActivity.SURFACE,9));
                featureInfo.addView(ui.heading("Explore native builds",18,MainActivity.WHITE));
                featureInfo.addView(ui.text("Find a community-made game port.",12,MainActivity.MUTED));
            }
            featureInfo.addView(ui.button("Browse catalog",false,()->ui.navigate("Recomps")));
        }
        int shown=0;
        LinearLayout grid=ui.column();parent.addView(grid);
        ArrayList<LinearLayout> rows=new ArrayList<>();
        int columns=widthDp>=900?3:widthDp>=600?2:1;
        if(store.featureVisible("roms")) {
            shown++;int files=0;Set<String> seen=new HashSet<>();
            for(int i=0;i<store.romRoots().length();i++) {
                JSONObject root=store.romRoots().optJSONObject(i);
                JSONArray roms=root.optJSONArray("roms");
                for(int j=0;j<roms.length();j++) {
                    JSONObject rom=roms.optJSONObject(j);
                    if(!seen.add(RomScanner.identity(rom.optString("uri"))))continue;
                    files++;
                }
            }
            LinearLayout c=sectionCard();c.addView(ui.heading("ROM collection",19,MainActivity.INK));
            c.addView(ui.text(files+" files · "+store.romRoots().length()+" folders",13,MainActivity.MUTED));
            c.addView(ui.button("Browse ROMs",false,()->ui.navigate("ROMs")));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(store.featureVisible("games")) {
            shown++;LinearLayout c=sectionCard();
            c.addView(ui.heading("Games",19,MainActivity.INK));
            c.addView(ui.text(ui.gameCount()+" installed",13,MainActivity.MUTED));
            c.addView(ui.button("Open games",false,()->ui.navigate("Games")));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(store.featureVisible("emulators")) {
            shown++;JSONArray emulators=store.emulators();
            LinearLayout c=sectionCard();c.addView(ui.heading("Emulators",19,MainActivity.INK));
            c.addView(ui.text(emulators.length()+" shortcuts",13,MainActivity.MUTED));
            c.addView(ui.button("Manage emulators",false,()->ui.navigate("Emulators")));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(store.featureVisible("quickActions")) {
            shown++;LinearLayout c=sectionCard();c.addView(ui.heading("Jump back in",19,MainActivity.INK));
            c.addView(ui.button("Choose ROM folder",false,ui::pickRomFolder));
            c.addView(ui.button("Browse recomps",false,()->ui.navigate("Recomps")));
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
        LinearLayout card=ui.column();card.setPadding(ui.dpSize(13),ui.dpSize(10),ui.dpSize(13),ui.dpSize(9));
        card.setBackground(ui.rounded(MainActivity.SURFACE,11));return card;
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
