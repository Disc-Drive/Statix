package app.modport;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

final class RecompScreen {
    private final MainActivity ui;
    private final ModStore store;
    private final RecompDownloads downloads;
    private LinearLayout results,downloadList;
    private String query="",platform="All platforms",type="All types";
    private int limit=40;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable poll=new Runnable(){public void run(){if(!ui.isWorking())fillDownloads();handler.postDelayed(this,2000);}};
    RecompScreen(MainActivity ui,ModStore store){this.ui=ui;this.store=store;downloads=new RecompDownloads(ui,store);}

    static void refresh(MainActivity ui,ModStore store) {
        ui.work("Loading recomps",()->{
            JSONArray parsed=RecompCatalog.fetch();
            JSONArray previous=store.recomps();long previousTime=store.state.optLong("recompFetchedAt");
            store.state.put("recomps",parsed).put("recompFetchedAt",System.currentTimeMillis());
            try{store.save();}catch(Exception e){store.state.put("recomps",previous).put("recompFetchedAt",previousTime);throw e;}
            ui.setTab("Recomps");return "";
        });
    }
    void render(LinearLayout parent) {
        parent.addView(ui.heading("Recomps & ports",28,MainActivity.NAVY));
        parent.addView(ui.text("Catalog: Recompa · APKs from the authors’ GitHub releases",13,MainActivity.MUTED));
        if(store.state.optLong("recompFetchedAt")>0)parent.addView(ui.text("Updated "+
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT)
                        .format(new Date(store.state.optLong("recompFetchedAt"))),12,MainActivity.MUTED));
        parent.addView(ui.button(store.recomps().length()==0?"Load catalog":"Refresh catalog",true,()->refresh(ui,store)));
        parent.addView(ui.button("Mods & themes",false,()->ui.navigate("Browse")));
        downloadList=ui.column();parent.addView(downloadList);fillDownloads();
        EditText search=new EditText(ui);search.setSingleLine(true);search.setHint("Search recomps, games, authors…");
        search.setTextColor(MainActivity.NAVY);search.setHintTextColor(MainActivity.MUTED);parent.addView(search);
        TreeSet<String> platforms=new TreeSet<>(),types=new TreeSet<>();
        for(int i=0;i<store.recomps().length();i++){
            JSONObject entry=store.recomps().optJSONObject(i);
            platforms.add(entry.optString("platform"));types.add(entry.optString("type"));
        }
        ArrayList<String> platformLabels=new ArrayList<>();platformLabels.add("All platforms");platformLabels.addAll(platforms);
        ArrayList<String> typeLabels=new ArrayList<>();typeLabels.add("All types");typeLabels.addAll(types);
        Spinner pf=ui.spinner(platformLabels),tf=ui.spinner(typeLabels);parent.addView(pf);parent.addView(tf);
        results=ui.column();parent.addView(results);
        pf.setOnItemSelectedListener(listener(index->{platform=platformLabels.get(index);limit=40;fill();}));
        tf.setOnItemSelectedListener(listener(index->{type=typeLabels.get(index);limit=40;fill();}));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();limit=40;fill();}
            public void afterTextChanged(Editable s){}
        });
        parent.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){handler.removeCallbacks(poll);handler.postDelayed(poll,2000);}
            public void onViewDetachedFromWindow(View v){handler.removeCallbacks(poll);}
        });
        // The content view may already be attached before this screen is constructed.
        if(parent.isAttachedToWindow())handler.postDelayed(poll,2000);
        fill();
    }
    interface Selection {void apply(int index);}
    private AdapterView.OnItemSelectedListener listener(Selection selection) {
        return new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> p,View v,int index,long id){selection.apply(index);}
        };
    }
    private void fill() {
        results.removeAllViews();int total=0,shown=0;
        for(int i=0;i<store.recomps().length();i++) {
            JSONObject entry=store.recomps().optJSONObject(i);
            if(!platform.equals("All platforms")&&!platform.equals(entry.optString("platform")))continue;
            if(!type.equals("All types")&&!type.equals(entry.optString("type")))continue;
            String hay=(entry.optString("name")+" "+entry.optString("repo")+" "+entry.optString("description")).toLowerCase(Locale.ROOT);
            if(!hay.contains(query.toLowerCase(Locale.ROOT)))continue;
            total++;if(shown>=limit)continue;shown++;
            LinearLayout c=ui.card(results);
            c.addView(AppIcons.row(ui,entry.optString("name"),entry.optString("package"),20,MainActivity.NAVY));
            c.addView(ui.text(entry.optString("platform")+" · "+entry.optString("type")+" · "+entry.optString("version"),13,MainActivity.MUTED));
            c.addView(ui.text(entry.optString("repo"),12,MainActivity.MUTED));
            String incompatible=RecompCatalog.incompatibility(entry,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
            if(!incompatible.isEmpty())c.addView(ui.text(incompatible,13,MainActivity.NAVY));
            c.addView(ui.button("Details & download",false,()->details(entry)));
        }
        if(total==0)ui.note(results,store.recomps().length()==0?"No catalog loaded":"No matches",
                store.recomps().length()==0?"Load the Recompa catalog to browse Android releases.":"Try another search or filter.");
        else {
            results.addView(ui.text(shown+" of "+total+" releases",13,MainActivity.MUTED));
            if(total>shown)results.addView(ui.button("Show more",false,()->{limit+=40;fill();}));
        }
    }
    private void details(JSONObject entry) {
        LinearLayout body=ui.column();body.setPadding(30,12,30,16);
        body.addView(AppIcons.row(ui,entry.optString("name"),entry.optString("package"),20,MainActivity.WHITE));
        body.addView(ui.text(entry.optString("description"),14,MainActivity.WHITE));
        body.addView(ui.text(entry.optString("version")+" · "+entry.optString("platform")+"\n"+entry.optString("repo")+
                "\n"+entry.optString("assetName")+" · "+size(entry.optLong("size",-1)),13,MainActivity.LIME));
        JSONArray assets=entry.optJSONArray("assets");
        if(assets!=null&&assets.length()>0) {
            body.addView(ui.heading("Game files",17,MainActivity.WHITE));
            for(int i=0;i<Math.min(assets.length(),12);i++){
                JSONObject asset=assets.optJSONObject(i);if(asset==null)continue;
                body.addView(ui.text(asset.optString("label",asset.optString("id","Game data"))+
                        "\n"+asset.optString("instructions_md",""),13,MainActivity.WHITE));
            }
        }
        String incompatible=RecompCatalog.incompatibility(entry,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
        if(!incompatible.isEmpty())body.addView(ui.text(incompatible,14,MainActivity.LIME));
        ScrollView scroll=new ScrollView(ui);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui).setTitle("Release details").setView(scroll).setNegativeButton("Close",null).create();
        body.addView(ui.button("Project page",false,()->openProject(entry.optString("repo"))));
        if(incompatible.isEmpty()&&downloads.existing(entry)==null)
            body.addView(ui.button("Download APK · "+size(entry.optLong("size",-1)),true,()->{
                dialog.dismiss();
                ui.work("Starting download",()->{downloads.enqueue(entry);ui.setTab("Recomps");return "Download started";});
            }));
        else if(downloads.existing(entry)!=null)body.addView(ui.text("This release is in Downloads.",13,MainActivity.LIME));
        dialog.show();
    }
    private void openProject(String repo) {
        try{ui.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+repo)));}
        catch(ActivityNotFoundException e){ui.showError("No browser installed");}
    }
    private void fillDownloads() {
        if(downloadList==null)return;downloadList.removeAllViews();
        if(store.recompDownloads().length()==0)return;
        downloadList.addView(ui.heading("Downloads",22,MainActivity.NAVY));
        for(int i=store.recompDownloads().length()-1;i>=0;i--) {
            JSONObject record=store.recompDownloads().optJSONObject(i);
            RecompDownloads.Status status=downloads.status(record);
            LinearLayout c=ui.card(downloadList);
            c.addView(AppIcons.row(ui,record.optString("name"),record.optString("package"),17,MainActivity.NAVY));
            c.addView(ui.text(record.optString("version")+" · "+status.label+
                    (status.total>0?" · "+size(status.downloaded)+" / "+size(status.total):""),13,MainActivity.MUTED));
            if(status.code==DownloadManager.STATUS_SUCCESSFUL) {
                c.addView(ui.button("Verify & open APK",true,()->{
                    final Uri[] verified={null};
                    ui.work("Checking APK",()->{verified[0]=downloads.verify(record);return "";},()->{
                        try{ui.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(verified[0],"application/vnd.android.package-archive")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
                        catch(Exception e){ui.showError("Could not open the Android installer: "+e.getMessage());}
                    });
                }));
            }
            c.addView(ui.button(status.code==DownloadManager.STATUS_RUNNING||status.code==DownloadManager.STATUS_PENDING?"Cancel download":"Remove download",false,()->
                    new AlertDialog.Builder(ui).setTitle("Remove download?").setMessage("Deletes the downloaded APK, not the installed app.")
                            .setNegativeButton("Keep",null).setPositiveButton("Remove",(d,w)->ui.work("Removing download",()->{
                                downloads.remove(record);return "";
                            })).show()));
        }
    }
    private static String size(long bytes){return bytes<0?"Size unknown":String.format(Locale.ROOT,"%.1f MiB",bytes/(1024.0*1024.0));}
}
