package app.modport;

import android.app.AlertDialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.text.DateFormat;
import java.util.*;

final class RomScreen {
    private final MainActivity ui;
    private final ModStore store;
    private LinearLayout results;
    private String query="",system="All systems";
    private int limit=100;
    RomScreen(MainActivity ui,ModStore store) {this.ui=ui;this.store=store;}

    void render(LinearLayout parent) {
        LinearLayout intro=ui.column();
        intro.addView(ui.text("YOUR FILES",10,MainActivity.ORANGE));
        intro.addView(ui.heading("ROM collection",27,MainActivity.INK));
        parent.addView(intro);
        parent.addView(ui.button("Choose ROM folder",true,ui::pickRomFolder));
        if(store.romRoots().length()>0)parent.addView(ui.button("Rescan saved folders",false,()->ui.work("Scanning ROM folders",()->{
            int scanned=0;ArrayList<String> errors=new ArrayList<>();
            for(int i=0;i<store.romRoots().length();i++) {
                JSONObject previous=store.romRoots().getJSONObject(i);
                try {
                    JSONObject next=new RomScanner(ui.getContentResolver()).scan(
                            android.net.Uri.parse(previous.getString("uri")),ui::updateProgress);
                    store.putRomRoot(next);scanned++;
                }catch(Exception error){errors.add(previous.optString("label")+": "+error.getMessage());}
            }
            ui.setTab("ROMs");
            if(!errors.isEmpty())throw new java.io.IOException("Could not rescan:\n"+String.join("\n",errors));
            return "";
        })));
        for(int i=0;i<store.romRoots().length();i++) {
            JSONObject root=store.romRoots().optJSONObject(i);
            LinearLayout c=ui.card(parent);c.addView(ui.text("SAVED FOLDER",10,MainActivity.ORANGE));
            c.addView(ui.heading(root.optString("label"),17,MainActivity.INK));
            c.addView(ui.text(root.optJSONArray("roms").length()+" matching files · "+root.optInt("folders")+" folders · scanned "+
                    DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,java.util.Locale.US).format(new Date(root.optLong("scannedAt"))),12,MainActivity.MUTED));
            if(root.optBoolean("limited")||root.optInt("warnings")>0)c.addView(ui.text("Partial scan: "+root.optInt("warnings")+" unreadable/skipped folders or entries"+
                    (root.optBoolean("limited")?" · scan limit reached":"")+". Try a smaller folder.",13,MainActivity.INK));
            c.addView(ui.button("Forget scan folder",false,()->new AlertDialog.Builder(ui).setTitle("Forget this scan?")
                    .setMessage("Remove this folder from your collection?")
                    .setNegativeButton("Cancel",null).setPositiveButton("Forget",(d,w)->ui.work("Forgetting ROM scan",()->{
                        for(int j=store.romRoots().length()-1;j>=0;j--)
                            if(store.romRoots().getJSONObject(j).getString("uri").equals(root.getString("uri")))store.romRoots().remove(j);
                        store.save();return "";
                    })).show()));
        }
        EditText search=new EditText(ui);search.setSingleLine(true);search.setTextColor(MainActivity.INK);
        search.setHintTextColor(MainActivity.MUTED);search.setHint("Search ROM names or paths…");
        search.setTextSize(14);
        search.setPadding(ui.dpSize(14),ui.dpSize(7),ui.dpSize(14),ui.dpSize(7));
        search.setBackground(ui.rounded(MainActivity.SURFACE,9));parent.addView(search);
        TreeSet<String> systems=new TreeSet<>();
        for(JSONObject rom:allRoms())systems.add(rom.optString("system"));
        ArrayList<String> labels=new ArrayList<>();labels.add("All systems");labels.addAll(systems);
        LinearLayout systemFilter=ui.column();
        TextView systemLabel=ui.text("FILTER BY SYSTEM",10,MainActivity.MUTED);
        systemLabel.setPadding(ui.dpSize(2),ui.dpSize(8),0,ui.dpSize(2));
        systemFilter.addView(systemLabel);
        Spinner filter=ui.spinner(labels);filter.setContentDescription("Filter ROM library by system");
        systemFilter.addView(filter);parent.addView(systemFilter);
        results=ui.column();parent.addView(results);
        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> p){}
            public void onItemSelected(AdapterView<?> p,View v,int index,long id){system=labels.get(index);limit=100;fill();}
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();limit=100;fill();}
            public void afterTextChanged(Editable s){}
        });
        fill();
    }
    private ArrayList<JSONObject> allRoms() {
        ArrayList<JSONObject> entries=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<store.romRoots().length();i++){
            JSONArray roms=store.romRoots().optJSONObject(i).optJSONArray("roms");
            for(int j=0;j<roms.length();j++)if(seen.add(RomScanner.identity(roms.optJSONObject(j).optString("uri"))))entries.add(roms.optJSONObject(j));
        }
        entries.sort(Comparator.comparing(r->r.optString("name").toLowerCase(Locale.ROOT)));return entries;
    }
    private void fill() {
        results.removeAllViews();int count=0,shown=0;
        for(JSONObject rom:allRoms()) {
            if(!system.equals("All systems")&&!system.equals(rom.optString("system")))continue;
            if(!(rom.optString("name")+" "+rom.optString("path")).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;
            count++;if(shown>=limit)continue;shown++;
            LinearLayout c=ui.card(results);
            LinearLayout titleRow=ui.row();
            LinearLayout identification=ui.column();
            identification.addView(ui.text(rom.optString("system").toUpperCase(Locale.ROOT),10,MainActivity.ORANGE));
            identification.addView(ui.heading(rom.optString("name"),17,MainActivity.INK));
            titleRow.addView(identification,new LinearLayout.LayoutParams(0,-2,1));
            long size=rom.optLong("size",-1);
            titleRow.addView(ui.text(size>=0?String.format(Locale.ROOT,"%.1f MiB",size/(1024.0*1024.0)):"",11,MainActivity.MUTED));
            c.addView(titleRow);
            TextView path=ui.text(rom.optString("path"),11,MainActivity.MUTED);
            path.setSingleLine(true);path.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);c.addView(path);
            c.addView(ui.button("Open with emulator",true,()->new Emulation(ui,store).open(rom)));
        }
        if(count==0)ui.note(results,"No ROMs found","Choose a folder or change your filters.");
        else {
            results.addView(ui.text("Showing "+shown+" of "+count+" matching files",13,MainActivity.MUTED));
            if(count>shown)results.addView(ui.button("Show 100 more",false,()->{limit+=100;fill();}));
        }
    }
}
