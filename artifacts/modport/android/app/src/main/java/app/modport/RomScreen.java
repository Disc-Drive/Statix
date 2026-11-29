package app.modport;

import android.app.AlertDialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

final class RomScreen {
    private final MainActivity ui;
    private final ModStore store;
    private LinearLayout results;
    private String query="",system="All systems";
    private int limit=100;
    RomScreen(MainActivity ui,ModStore store){this.ui=ui;this.store=store;}

    void render(LinearLayout parent){
        LinearLayout header=ui.row();
        header.addView(ui.heading("ROMs",27,MainActivity.INK),new LinearLayout.LayoutParams(0,-2,1));
        header.addView(ui.button("Add folder",false,ui::pickRomFolder));
        header.addView(ui.button("Folders ("+store.romRoots().length()+")",false,this::folders));parent.addView(header);
        parent.addView(ui.text("Hold a cover to change artwork",12,MainActivity.MUTED));
        LinearLayout controls=ui.row();parent.addView(controls);
        EditText search=new EditText(ui);search.setSingleLine(true);search.setTextColor(MainActivity.INK);
        search.setHintTextColor(MainActivity.MUTED);search.setHint("Search ROMs");search.setTextSize(14);
        search.setPadding(ui.dpSize(12),0,ui.dpSize(12),0);search.setBackground(ui.rounded(MainActivity.SURFACE,9));
        controls.addView(search,new LinearLayout.LayoutParams(0,ui.dpSize(44),1));
        TreeSet<String> systems=new TreeSet<>();for(JSONObject rom:allRoms())systems.add(rom.optString("system"));
        ArrayList<String> choices=new ArrayList<>();choices.add("All systems");choices.addAll(systems);
        Button filter=ui.button("All systems ▾",false,()->{});
        filter.setContentDescription("Filter ROM library by system");
        filter.setOnClickListener(v->new AlertDialog.Builder(ui).setTitle("System")
                .setSingleChoiceItems(choices.toArray(new String[0]),choices.indexOf(system),(d,index)->{
                    system=choices.get(index);filter.setText(system+" ▾");limit=100;d.dismiss();fill();
                }).setNegativeButton("Cancel",null).show());
        filter.setMaxWidth(ui.dpSize(160));filter.setSingleLine(true);filter.setEllipsize(TextUtils.TruncateAt.END);controls.addView(filter);
        results=ui.column();results.setTag("romGrid");parent.addView(results);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();limit=100;fill();}
            public void afterTextChanged(Editable s){}
        });fill();
    }
    private void folders(){
        LinearLayout content=ui.column();content.setPadding(ui.dpSize(16),0,ui.dpSize(16),0);
        if(store.romRoots().length()==0)content.addView(ui.text("No saved folders",15,MainActivity.MUTED));
        for(int i=0;i<store.romRoots().length();i++){
            JSONObject root=store.romRoots().optJSONObject(i);if(root==null)continue;
            LinearLayout card=ui.card(content);card.addView(ui.heading(root.optString("label"),17,MainActivity.INK));
            JSONArray roms=root.optJSONArray("roms");card.addView(ui.text((roms==null?0:roms.length())+" ROMs",13,MainActivity.MUTED));
            if(root.optBoolean("limited")||root.optInt("warnings")>0)card.addView(ui.text("Partial scan · "+root.optInt("warnings")+" skipped entries",12,MainActivity.ORANGE));
            card.addView(ui.button("Forget folder",false,()->new AlertDialog.Builder(ui).setTitle("Forget this scan?")
                    .setMessage("Remove this folder from your collection?").setNegativeButton("Cancel",null)
                    .setPositiveButton("Forget",(d,w)->ui.work("Forgetting folder",()->{
                        for(int j=store.romRoots().length()-1;j>=0;j--)if(store.romRoots().getJSONObject(j).optString("uri").equals(root.optString("uri")))store.romRoots().remove(j);
                        store.save();return "";
                    })).show()));
        }
        ScrollView scroll=new ScrollView(ui);scroll.addView(content);
        new AlertDialog.Builder(ui).setTitle("ROM folders").setView(scroll).setNegativeButton("Close",null)
                .setNeutralButton("Add folder",(d,w)->ui.pickRomFolder())
                .setPositiveButton("Rescan",(d,w)->rescan()).show();
    }
    private void rescan(){
        ui.work("Scanning ROM folders",()->{
            ArrayList<String> errors=new ArrayList<>();
            for(int i=0;i<store.romRoots().length();i++){
                JSONObject root=store.romRoots().getJSONObject(i);
                try{store.putRomRoot(new RomScanner(ui.getContentResolver()).scan(android.net.Uri.parse(root.getString("uri")),ui::updateProgress));}
                catch(Exception error){errors.add(root.optString("label")+": "+error.getMessage());}
            }
            ui.setTab("ROMs");if(!errors.isEmpty())throw new java.io.IOException(String.join("\n",errors));return "";
        });
    }
    private ArrayList<JSONObject> allRoms(){
        ArrayList<JSONObject> entries=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<store.romRoots().length();i++){
            JSONObject root=store.romRoots().optJSONObject(i);if(root==null)continue;
            JSONArray roms=root.optJSONArray("roms");if(roms==null)continue;
            for(int j=0;j<roms.length();j++){
                JSONObject rom=roms.optJSONObject(j);if(rom!=null&&seen.add(RomScanner.identity(rom.optString("uri"))))entries.add(rom);
            }
        }
        entries.sort(Comparator.comparing(r->RomArtwork.title(r).toLowerCase(Locale.ROOT)));return entries;
    }
    private void fill(){
        results.removeAllViews();int count=0,shown=0;
        int width=Math.round(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density)-44;
        int columns=Math.max(2,width/145),tileWidth=Math.max(100,width/columns-12);
        LinearLayout row=null;
        for(JSONObject rom:allRoms()){
            if(!system.equals("All systems")&&!system.equals(rom.optString("system")))continue;
            if(!(RomArtwork.title(rom)+" "+rom.optString("path")).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;
            count++;if(shown>=limit)continue;
            if(shown%columns==0){row=ui.row();row.setGravity(Gravity.TOP);results.addView(row);}shown++;
            LinearLayout tile=ui.column();tile.setTag("rom:"+rom.optString("uri"));tile.setPadding(ui.dpSize(5),ui.dpSize(7),ui.dpSize(5),ui.dpSize(8));
            tile.setBackground(ui.rounded(MainActivity.SURFACE,12));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(ui.dpSize(4),ui.dpSize(5),ui.dpSize(4),ui.dpSize(5));row.addView(tile,lp);
            CoverView cover=new CoverView(ui);RomArtwork.bind(cover,rom,store.recomps());
            tile.addView(cover,new LinearLayout.LayoutParams(-1,ui.dpSize(tileWidth*1.38f)));
            TextView title=ui.heading(RomArtwork.title(rom),14,MainActivity.INK);title.setMinLines(2);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);tile.addView(title);
            TextView systemLabel=ui.text(rom.optString("system"),10,MainActivity.MUTED);
            systemLabel.setSingleLine(true);systemLabel.setEllipsize(TextUtils.TruncateAt.END);tile.addView(systemLabel);
            tile.setFocusable(true);tile.setClickable(true);tile.setContentDescription("Choose emulator for "+RomArtwork.title(rom));
            tile.setOnClickListener(v->new Emulation(ui,store).open(rom));
            cover.setOnClickListener(v->tile.performClick());title.setOnClickListener(v->tile.performClick());
            tile.setOnLongClickListener(v->{ui.pickRomArtwork(rom);return true;});
            cover.setOnLongClickListener(v->tile.performLongClick());title.setOnLongClickListener(v->tile.performLongClick());
            tile.setOnFocusChangeListener((v,focused)->{android.graphics.drawable.GradientDrawable bg=ui.rounded(MainActivity.SURFACE,12);
                if(focused)bg.setStroke(ui.dpSize(2),MainActivity.ORANGE);tile.setBackground(bg);});
        }
        if(row!=null&&shown%columns!=0)for(int i=shown%columns;i<columns;i++)row.addView(new View(ui),new LinearLayout.LayoutParams(0,1,1));
        if(count==0)ui.note(results,"No ROMs found",store.romRoots().length()==0?"Add a ROM folder to start your collection.":"Change your search or system filter.");
        else{
            results.addView(ui.text(shown+" of "+count+" ROMs",12,MainActivity.MUTED));
            if(count>shown)results.addView(ui.button("Show 100 more",false,()->{limit+=100;fill();}));
        }
    }
}
