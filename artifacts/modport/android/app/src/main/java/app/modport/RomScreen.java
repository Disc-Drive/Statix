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
        parent.addView(ui.heading("Your ROM collection",28,MainActivity.NAVY));
        parent.addView(ui.text("Read-only scans of folders you select, including SD-card folders Android exposes. Files are identified by extension—not verified against a game database. Disc tracks and playlists count separately.",14,MainActivity.MUTED));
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
            return "Rescanned "+scanned+" folders."+(errors.isEmpty()?"":"\nPrevious results were kept for folders that failed:\n"+String.join("\n",errors));
        })));
        for(int i=0;i<store.romRoots().length();i++) {
            JSONObject root=store.romRoots().optJSONObject(i);
            LinearLayout c=ui.card(parent);c.addView(ui.heading(root.optString("label"),18,MainActivity.NAVY));
            c.addView(ui.text(root.optJSONArray("roms").length()+" matching files · "+root.optInt("folders")+" folders read\nLast scan: "+
                    DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(root.optLong("scannedAt"))),13,MainActivity.MUTED));
            if(root.optBoolean("limited")||root.optInt("warnings")>0)c.addView(ui.text("Partial scan: "+root.optInt("warnings")+" unreadable/skipped folders or entries"+
                    (root.optBoolean("limited")?" · safety/time limit reached":"")+". Choose a smaller folder to scan more thoroughly.",13,MainActivity.NAVY));
            c.addView(ui.button("Forget scan folder",false,()->new AlertDialog.Builder(ui).setTitle("Forget this scan?")
                    .setMessage("Removes this folder’s cached results from Modport only. No ROM files are deleted or changed.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Forget",(d,w)->ui.work("Forgetting ROM scan",()->{
                        for(int j=store.romRoots().length()-1;j>=0;j--)
                            if(store.romRoots().getJSONObject(j).getString("uri").equals(root.getString("uri")))store.romRoots().remove(j);
                        store.save();return "Scan removed. ROM files were not changed.";
                    })).show()));
        }
        EditText search=new EditText(ui);search.setSingleLine(true);search.setTextColor(MainActivity.NAVY);
        search.setHintTextColor(MainActivity.MUTED);search.setHint("Search ROM names or paths…");parent.addView(search);
        TreeSet<String> systems=new TreeSet<>();
        for(JSONObject rom:allRoms())systems.add(rom.optString("system"));
        ArrayList<String> labels=new ArrayList<>();labels.add("All systems");labels.addAll(systems);
        Spinner filter=ui.spinner(labels);parent.addView(filter);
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
            LinearLayout c=ui.card(results);c.addView(ui.heading(rom.optString("name"),17,MainActivity.NAVY));
            long size=rom.optLong("size",-1);
            c.addView(ui.text(rom.optString("system")+"\n"+rom.optString("path")+
                    (size>=0?"\n"+String.format(Locale.ROOT,"%.1f MiB",size/(1024.0*1024.0)):"\nSize unavailable"),12,MainActivity.MUTED));
        }
        if(count==0)ui.note(results,"No matching ROM files","Choose a folder containing your legally obtained ROMs, or change the search and system filter. ZIP and 7z files are listed as unverified archives; their contents are not scanned.");
        else {
            results.addView(ui.text("Showing "+shown+" of "+count+" matching files",13,MainActivity.MUTED));
            if(count>shown)results.addView(ui.button("Show 100 more",false,()->{limit+=100;fill();}));
        }
    }
}
