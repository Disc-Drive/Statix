package app.modport;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.*;
import org.json.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** User-selected home sections, backed by live on-device state. */
final class DashboardScreen {
    static final String[] KEYS={"games","downloads","roms","emulators"};
    static final String[] LABELS={"Installed","Download activity","ROM collection","Emulators"};
    private final MainActivity ui;
    private final ModStore store;
    DashboardScreen(MainActivity ui,ModStore store) {this.ui=ui;this.store=store;}

    void render(LinearLayout parent) {
        int widthDp=(int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);
        LinearLayout masthead=ui.column();masthead.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title=ui.heading(store.featureVisible("games")?"Installed":"Home",widthDp>=600?29:27,MainActivity.INK);
        title.setGravity(Gravity.CENTER);masthead.addView(title);
        int installedCount=ui.gameCount();
        TextView count=ui.text(installedCount+(installedCount==1?" game":" games"),13,MainActivity.MUTED);
        count.setGravity(Gravity.CENTER);masthead.addView(count);
        LinearLayout actions=ui.row();actions.setGravity(Gravity.CENTER);
        actions.addView(ui.button("Refresh",false,ui::refreshGameLibrary));
        Button customize=ui.button("Customize dashboard",false,this::customize);
        customize.setContentDescription("Customize dashboard sections");
        actions.addView(customize);masthead.addView(actions);parent.addView(masthead);
        if(store.featureVisible("games"))installedGames(parent,widthDp);
        if(store.featureVisible("downloads"))downloadActivity(parent);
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
        if(store.featureVisible("emulators")) {
            shown++;JSONArray emulators=store.emulators();
            LinearLayout c=sectionCard();c.addView(ui.heading("Emulators",19,MainActivity.INK));
            c.addView(ui.text(emulators.length()+" shortcuts",13,MainActivity.MUTED));
            c.addView(ui.button("Manage emulators",false,()->ui.navigate("Emulators")));
            addGridCard(grid,rows,c,shown-1,columns);
        }
        if(shown==0&&!store.featureVisible("games")&&!store.featureVisible("downloads"))
            ui.note(parent,"Your dashboard is clear","Use Customize dashboard to add a section.");
    }
    private void installedGames(LinearLayout parent,int width){
        JSONArray games=ui.installedGameApps();LinearLayout collection=ui.column();collection.setTag("installedGameCollection");parent.addView(collection);
        if(games.length()==0){
            LinearLayout empty=ui.card(collection);
            empty.addView(ui.heading("No installed games yet",18,MainActivity.INK));
            empty.addView(ui.text("Games installed on this device appear here.",13,MainActivity.MUTED));
            empty.addView(ui.button("Browse recomps",true,()->ui.navigate("Recomps")));return;
        }
        int columns=width>=900?3:width>=600?2:1;
        int tileWidth=Math.min(280,(Math.min(width-44,960)-columns*12)/columns);
        LinearLayout row=null;
        for(int i=0;i<games.length();i++){
            JSONObject game=games.optJSONObject(i);String pkg=game.optString("package");
            if(i%columns==0){row=ui.row();row.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.TOP);collection.addView(row);}
            LinearLayout tile=sectionCard();tile.setTag("installed:"+pkg);
            tile.setPadding(ui.dpSize(16),ui.dpSize(20),ui.dpSize(16),ui.dpSize(18));tile.setGravity(Gravity.CENTER);
            LinearLayout identity=AppIcons.row(ui,game.optString("name"),pkg,22,MainActivity.INK);
            identity.setOrientation(LinearLayout.VERTICAL);identity.setGravity(Gravity.CENTER);
            identity.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(ui.dpSize(76),ui.dpSize(76)));
            TextView label=(TextView)identity.getChildAt(1);label.setGravity(Gravity.CENTER);label.setMinLines(2);label.setMaxLines(2);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nameParams=new LinearLayout.LayoutParams(-1,-2);nameParams.topMargin=ui.dpSize(12);label.setLayoutParams(nameParams);
            tile.addView(identity);
            tile.setFocusable(true);tile.setClickable(true);tile.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            tile.setContentDescription("Open "+game.optString("name"));
            tile.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                    super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());
                }
            });
            tile.setOnClickListener(v->{if(!ui.isWorking())ui.openInstalledGame(pkg);});
            tile.setOnFocusChangeListener((v,focused)->{
                android.graphics.drawable.GradientDrawable background=ui.rounded(MainActivity.SURFACE,12);
                if(focused)background.setStroke(ui.dpSize(2),MainActivity.ORANGE);
                tile.setBackground(background);
            });
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(ui.dpSize(tileWidth),-2);
            params.setMargins(ui.dpSize(6),ui.dpSize(8),ui.dpSize(6),ui.dpSize(14));row.addView(tile,params);
        }
    }
    private void downloadActivity(LinearLayout parent){
        LinearLayout card=ui.card(parent);card.setTag("dashboardDownloads");
        card.addView(ui.heading("Downloads",19,MainActivity.INK));
        JSONArray records=store.recompDownloads();RecompDownloads downloads=new RecompDownloads(ui,store);
        int active=0,ready=0,failed=0;
        for(int i=0;i<records.length();i++){
            int code=downloads.status(records.optJSONObject(i)).code;
            if(code==DownloadManager.STATUS_SUCCESSFUL)ready++;
            else if(code==DownloadManager.STATUS_FAILED)failed++;else active++;
        }
        card.addView(ui.text(records.length()==0?"No downloads yet":
                active+" active · "+ready+" downloaded"+(failed==0?"":" · "+failed+" need attention"),13,MainActivity.MUTED));
        for(int i=records.length()-1;i>=Math.max(0,records.length()-3);i--){
            JSONObject record=records.optJSONObject(i);
            card.addView(AppIcons.row(ui,record.optString("name"),record.optString("package"),14,MainActivity.INK));
            card.addView(ui.text(downloads.status(record).label,12,MainActivity.MUTED));
        }
        card.addView(ui.button("Open downloads",false,()->ui.navigate("Downloads")));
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
