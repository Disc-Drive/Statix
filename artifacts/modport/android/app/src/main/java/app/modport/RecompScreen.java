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
    private static final String PREFS="recomp_browser";
    private final MainActivity ui;
    private final ModStore store;
    private final RecompDownloads downloads;
    private LinearLayout results,downloadList;
    private String query="",platform="All platforms",type="All types",
            compatibility="All builds",sort="Recently updated";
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
        int screenDp=(int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);
        restorePreferences();
        LinearLayout toolbar=ui.row();
        LinearLayout title=ui.column();
        title.addView(ui.heading("Recomps",screenDp>=520?25:26,MainActivity.INK));
        String updated=store.state.optLong("recompFetchedAt")>0?" · Updated "+
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT)
                        .format(new Date(store.state.optLong("recompFetchedAt"))):"";
        title.addView(ui.text("RECOMPA  /  NATIVE BUILDS"+updated,10,MainActivity.MUTED));
        Button refreshButton=ui.button(store.recomps().length()==0?"Load catalog":"Refresh catalog",true,()->refresh(ui,store));
        Button downloadsButton=ui.button("Downloads",false,()->ui.navigate("Downloads"));
        if(screenDp>=520) {
            toolbar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            toolbar.addView(refreshButton);toolbar.addView(downloadsButton);parent.addView(toolbar);
        } else {
            parent.addView(title);
            LinearLayout actions=ui.row();actions.addView(refreshButton);actions.addView(downloadsButton);parent.addView(actions);
        }

        EditText search=new EditText(ui);search.setSingleLine(true);search.setHint("Search games, platforms or projects");
        search.setTextColor(MainActivity.INK);search.setHintTextColor(MainActivity.MUTED);
        search.setTextSize(14);search.setPadding(ui.dpSize(13),ui.dpSize(7),ui.dpSize(13),ui.dpSize(7));
        search.setBackground(ui.rounded(MainActivity.SURFACE,10));search.setText(query);
        search.setContentDescription("Search the full Recomp catalog");

        TreeSet<String> platforms=new TreeSet<>(),types=new TreeSet<>();
        for(int i=0;i<store.recomps().length();i++){
            JSONObject entry=store.recomps().optJSONObject(i);if(entry==null)continue;
            if(!entry.optString("platform").isEmpty())platforms.add(entry.optString("platform"));
            if(!entry.optString("type").isEmpty())types.add(entry.optString("type"));
        }
        ArrayList<String> platformLabels=new ArrayList<>();platformLabels.add("All platforms");platformLabels.addAll(platforms);
        ArrayList<String> typeLabels=new ArrayList<>();typeLabels.add("All types");typeLabels.addAll(types);
        if(!platformLabels.contains(platform))platform="All platforms";
        if(!typeLabels.contains(type))type="All types";
        Spinner pf=ui.spinner(platformLabels),tf=ui.spinner(typeLabels);
        Spinner cf=ui.spinner(Arrays.asList(RecompBrowse.COMPATIBILITY));
        Spinner sf=ui.spinner(Arrays.asList(RecompBrowse.SORTS));
        Button reset=ui.button("Reset",false,()->reset(search,pf,tf,cf,sf,platformLabels,typeLabels));
        boolean handheldLandscape=screenDp>=700;
        LinearLayout searchRow=ui.row();searchRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams searchLp=new LinearLayout.LayoutParams(0,-2,1);
        searchLp.setMargins(0,ui.dpSize(2),ui.dpSize(7),ui.dpSize(2));
        searchRow.addView(search,searchLp);searchRow.addView(reset);parent.addView(searchRow);
        if(handheldLandscape) {
            LinearLayout controls=ui.row();
            addLabeledSelector(controls,"Platform",pf);
            addLabeledSelector(controls,"Build type",tf);
            addLabeledSelector(controls,"Device requirements",cf);
            addLabeledSelector(controls,"Sort by",sf);
            parent.addView(controls);
        } else {
            LinearLayout firstControls=ui.row();
            addLabeledSelector(firstControls,"Platform",pf);addLabeledSelector(firstControls,"Build type",tf);
            parent.addView(firstControls);
            LinearLayout secondControls=ui.row();
            addLabeledSelector(secondControls,"Device requirements",cf);addLabeledSelector(secondControls,"Sort by",sf);
            parent.addView(secondControls);
        }

        setSelection(pf,platformLabels,platform,"Platform","Platform");
        setSelection(tf,typeLabels,type,"Build type","Build type");
        setSelection(cf,Arrays.asList(RecompBrowse.COMPATIBILITY),compatibility,
                "Device requirements","Device requirements · Android + CPU only, not performance");
        setSelection(sf,Arrays.asList(RecompBrowse.SORTS),sort,"Sort by","Sort");
        results=ui.column();parent.addView(results);

        pf.setOnItemSelectedListener(listener(index->{platform=platformLabels.get(index);describe(pf,"Platform",platform);limit=40;persist("platform",platform);fill();}));
        tf.setOnItemSelectedListener(listener(index->{type=typeLabels.get(index);describe(tf,"Build type",type);limit=40;persist("type",type);fill();}));
        cf.setOnItemSelectedListener(listener(index->{compatibility=RecompBrowse.COMPATIBILITY[index];describe(cf,"Device requirements",compatibility);limit=40;persist("compatibility",compatibility);fill();}));
        sf.setOnItemSelectedListener(listener(index->{sort=RecompBrowse.SORTS[index];describe(sf,"Sort by",sort);limit=40;persist("sort",sort);fill();}));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();limit=40;persist("query",query);fill();}
            public void afterTextChanged(Editable s){}
        });
        fill();
    }
    private void addLabeledSelector(LinearLayout row,String label,Spinner spinner) {
        LinearLayout column=ui.column();
        TextView caption=ui.text(label,10,MainActivity.MUTED);
        caption.setPadding(ui.dpSize(2),ui.dpSize(4),0,ui.dpSize(2));column.addView(caption);
        column.addView(spinner,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMargins(ui.dpSize(2),ui.dpSize(1),ui.dpSize(5),ui.dpSize(2));row.addView(column,lp);
    }
    private void setSelection(Spinner spinner,List<String> options,String value,String purpose,String prompt) {
        int index=options.indexOf(value);spinner.setSelection(index<0?0:index);
        spinner.setPrompt(prompt);describe(spinner,purpose,index<0?options.get(0):value);
    }
    private void describe(Spinner spinner,String purpose,String value) {
        spinner.setContentDescription(purpose+": "+value+". Tap to choose.");
    }
    private void restorePreferences() {
        android.content.SharedPreferences prefs=ui.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        query=prefs.getString("query","");platform=prefs.getString("platform","All platforms");
        type=prefs.getString("type","All types");compatibility=prefs.getString("compatibility","All builds");
        sort=prefs.getString("sort","Recently updated");
        if(!Arrays.asList(RecompBrowse.SORTS).contains(sort))sort="Recently updated";
        if(!Arrays.asList(RecompBrowse.COMPATIBILITY).contains(compatibility))compatibility="All builds";
    }
    private void persist(String key,String value) {
        ui.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(key,value).apply();
    }
    private void reset(EditText search,Spinner pf,Spinner tf,Spinner cf,Spinner sf,List<String> platformLabels,List<String> typeLabels) {
        query="";platform="All platforms";type="All types";compatibility="All builds";
        sort="Recently updated";limit=40;
        ui.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().clear().apply();
        search.setText("");
        setSelection(pf,platformLabels,platform,"Platform","Platform");
        setSelection(tf,typeLabels,type,"Build type","Build type");
        setSelection(cf,Arrays.asList(RecompBrowse.COMPATIBILITY),compatibility,
                "Device requirements","Device requirements · Android + CPU only, not performance");
        setSelection(sf,Arrays.asList(RecompBrowse.SORTS),sort,"Sort by","Sort");fill();
    }
    void renderDownloads(LinearLayout parent) {
        parent.addView(ui.heading("Downloads",28,MainActivity.INK));
        parent.addView(ui.text("Recomp Android releases · download status updates automatically",13,MainActivity.MUTED));
        downloadList=ui.column();parent.addView(downloadList);
        fillDownloads();
        watchDownloads(parent);
    }
    private void watchDownloads(LinearLayout parent) {
        parent.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){handler.removeCallbacks(poll);handler.postDelayed(poll,2000);}
            public void onViewDetachedFromWindow(View v){handler.removeCallbacks(poll);}
        });
        if(parent.isAttachedToWindow())handler.postDelayed(poll,2000);
    }
    interface Selection {void apply(int index);}
    private AdapterView.OnItemSelectedListener listener(Selection selection) {
        return new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> p,View v,int index,long id){selection.apply(index);}
        };
    }
    private void fill() {
        if(results==null)return;
        results.removeAllViews();
        List<JSONObject> all=RecompBrowse.select(store.recomps(),query,platform,type,compatibility,sort,
                Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
        int total=all.size(),shown=Math.min(total,limit);
        if(total==0) {
            String heading=store.recomps().length()==0?"No catalog loaded":"No matching releases";
            String description=store.recomps().length()==0?"Load the Recompa catalog to browse Android releases.":
                    "Try a different search or reset one of the filters.";
            ui.note(results,heading,description);
            return;
        }
        boolean hasMetrics=false;
        for(int i=0;i<store.recomps().length();i++) {
            JSONObject entry=store.recomps().optJSONObject(i);
            if(entry==null)continue;
            if("Most downloaded".equals(sort)&&entry.optLong("downloads",-1)>=0){hasMetrics=true;break;}
            if("Highest rated".equals(sort)&&entry.optDouble("rating",-1)>=0&&entry.optInt("ratingCount")>0){hasMetrics=true;break;}
        }
        if(!hasMetrics&&("Most downloaded".equals(sort)||"Highest rated".equals(sort)))
            results.addView(ui.text("This saved catalog has no download or rating metadata yet. Refresh the catalog to update ranking data.",
                    11,MainActivity.MUTED));

        int widthDp=(int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);
        int columns=widthDp<520?2:widthDp<700?3:widthDp<850?4:6;
        LinearLayout row=null;
        for(int i=0;i<shown;i++) {
            if(i%columns==0){row=ui.row();row.setGravity(Gravity.TOP);results.addView(row);}
            JSONObject entry=all.get(i);
            LinearLayout c=ui.column();c.setPadding(ui.dpSize(6),ui.dpSize(6),ui.dpSize(6),ui.dpSize(8));
            c.setBackground(ui.rounded(MainActivity.SURFACE,10));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);
            cp.setMargins(ui.dpSize(3),ui.dpSize(4),ui.dpSize(3),ui.dpSize(4));row.addView(c,cp);
            ImageView cover=new ImageView(ui);cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
            cover.setBackground(ui.rounded(MainActivity.LINE,7));cover.setClipToOutline(true);
            int tileWidthDp=Math.max(88,(widthDp-44-columns*6)/columns);
            int coverHeightDp=widthDp>=700
                    ?Math.max(118,Math.min(168,Math.round(tileWidthDp*1.08f)))
                    :Math.max(148,Math.min(232,Math.round(tileWidthDp*1.32f)));
            c.addView(cover,new LinearLayout.LayoutParams(-1,ui.dpSize(coverHeightDp)));
            Artwork.bind(cover,entry,"cover");
            LinearLayout identity=AppIcons.row(ui,entry.optString("name"),entry.optString("package"),14,MainActivity.INK);
            TextView name=(TextView)identity.getChildAt(1);
            name.setMinLines(2);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.addView(identity);
            TextView metadata=ui.text(entry.optString("platform")+"  /  "+entry.optString("type"),10,MainActivity.MUTED);
            metadata.setSingleLine(true);metadata.setEllipsize(android.text.TextUtils.TruncateAt.END);c.addView(metadata);
            String status=RecompBrowse.compatibility(entry,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
            c.addView(ui.text(status,10,compatibilityColor(status)));
            String stats=RecompBrowse.stats(entry,sort);
            if(!stats.isEmpty()) {
                TextView stat=ui.text(stats,10,MainActivity.MUTED);stat.setMaxLines(2);
                stat.setEllipsize(android.text.TextUtils.TruncateAt.END);c.addView(stat);
            }
            c.setFocusable(true);c.setClickable(true);
            c.setOnClickListener(v->details(entry));
            c.setOnFocusChangeListener((v,focused)->{
                android.graphics.drawable.GradientDrawable background=ui.rounded(MainActivity.SURFACE,10);
                if(focused)background.setStroke(ui.dpSize(2),MainActivity.ORANGE);
                v.setBackground(background);
            });
            c.setContentDescription(entry.optString("name")+", "+entry.optString("platform")+", "+status+", details and download");
        }
        int remaining=shown%columns;
        if(row!=null&&remaining>0)for(int i=remaining;i<columns;i++) {
            LinearLayout.LayoutParams spacer=new LinearLayout.LayoutParams(0,1,1);
            spacer.setMargins(ui.dpSize(3),0,ui.dpSize(3),0);row.addView(new Space(ui),spacer);
        }
        TextView count=ui.text("Showing "+shown+" of "+total+" matching releases",12,MainActivity.MUTED);
        count.setPadding(ui.dpSize(2),ui.dpSize(7),0,ui.dpSize(4));results.addView(count);
        if(total>shown)results.addView(ui.button("Show 40 more",false,()->{limit+=40;fill();}));
    }
    private int compatibilityColor(String status) {
        if("Meets requirements".equals(status))return MainActivity.LIME;
        if("Not compatible".equals(status))return MainActivity.ORANGE;
        return MainActivity.MUTED;
    }
    private void details(JSONObject entry) {
        LinearLayout body=ui.column();body.setPadding(ui.dpSize(22),ui.dpSize(12),ui.dpSize(22),ui.dpSize(16));
        ImageView hero=new ImageView(ui);hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.setBackground(ui.rounded(MainActivity.LINE,12));hero.setClipToOutline(true);
        int viewport=(int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);
        body.addView(hero,new LinearLayout.LayoutParams(-1,ui.dpSize(viewport>=600?132:190)));
        Artwork.bind(hero,entry,"hero");
        body.addView(AppIcons.row(ui,entry.optString("name"),entry.optString("package"),20,MainActivity.INK));
        LinearLayout actions=viewport<600?ui.column():ui.row();body.addView(actions);
        body.addView(ui.text(entry.optString("description"),14,MainActivity.INK));
        body.addView(ui.text(entry.optString("version")+" · "+entry.optString("platform")+"\n"+entry.optString("repo")+
                "\n"+entry.optString("assetName")+" · "+size(entry.optLong("size",-1)),12,MainActivity.MUTED));
        String status=RecompBrowse.compatibility(entry,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
        body.addView(ui.text("Device requirements: "+status+" · Android version and CPU only; not a performance rating.",
                12,compatibilityColor(status)));
        String stats=RecompBrowse.stats(entry,sort);if(!stats.isEmpty())body.addView(ui.text(stats,12,MainActivity.MUTED));
        JSONArray assets=entry.optJSONArray("assets");
        if(assets!=null&&assets.length()>0) {
            body.addView(ui.heading("Game files",17,MainActivity.WHITE));
            for(int i=0;i<Math.min(assets.length(),12);i++){
                JSONObject asset=assets.optJSONObject(i);if(asset==null)continue;
                body.addView(ui.text(asset.optString("label",asset.optString("id","Game data"))+
                        "\n"+asset.optString("instructions_md",""),13,MainActivity.INK));
            }
        }
        ScrollView scroll=new ScrollView(ui);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui).setTitle("Release details").setView(scroll).setNegativeButton("Close",null).create();
        Intent installedLaunch=null;
        try {installedLaunch=ui.getPackageManager().getLaunchIntentForPackage(entry.optString("package"));} catch(Exception ignored) {}
        if(installedLaunch!=null) {
            Intent launch=installedLaunch;
            actions.addView(ui.button("Open installed build",true,()->{
                try{ui.startActivity(launch);}catch(Exception e){ui.showError("Could not open this build: "+e.getMessage());}
            }));
        }
        if(!"Not compatible".equals(status)&&downloads.existing(entry)==null)
            actions.addView(ui.button("Download APK · "+size(entry.optLong("size",-1)),true,()->{
                dialog.dismiss();
                ui.work("Starting download",()->{downloads.enqueue(entry);ui.setTab("Downloads");return "Download started";});
            }));
        else if(downloads.existing(entry)!=null)body.addView(ui.text("This release is in Downloads.",13,MainActivity.LIME));
        body.addView(ui.button("Project page",false,()->openProject(entry.optString("repo"))));
        dialog.show();
    }
    private void openProject(String repo) {
        try{ui.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+repo)));}
        catch(ActivityNotFoundException e){ui.showError("No browser installed");}
    }
    private void fillDownloads() {
        if(downloadList==null)return;downloadList.removeAllViews();
        if(store.recompDownloads().length()==0) {
            if("Downloads".equals(ui.currentTab()))ui.note(downloadList,"Nothing downloaded yet","Browse Recomps and choose an Android release to add it here.");
            return;
        }
        if(!"Downloads".equals(ui.currentTab()))downloadList.addView(ui.heading("Downloads",22,MainActivity.INK));
        for(int i=store.recompDownloads().length()-1;i>=0;i--) {
            JSONObject record=store.recompDownloads().optJSONObject(i);
            RecompDownloads.Status status=downloads.status(record);
            LinearLayout c=ui.card(downloadList);
            c.addView(AppIcons.row(ui,record.optString("name"),record.optString("package"),17,MainActivity.INK));
            c.addView(ui.text(record.optString("version")+" · "+status.label+
                    (status.total>0?" · "+size(status.downloaded)+" / "+size(status.total):""),13,MainActivity.MUTED));
            String installState=record.optString("autoInstall","");
            String installMessage="";
            if("awaitingPermission".equals(installState))installMessage="Waiting for installer permission";
            else if("permissionNeeded".equals(installState))installMessage="Allow Modport to install this package";
            else if("opened".equals(installState))installMessage="Installer opened";
            else if("pending".equals(installState)&&status.code==DownloadManager.STATUS_SUCCESSFUL)installMessage="Preparing installer";
            else if("failed".equals(installState))installMessage=record.optString("installError","Install could not be prepared");
            if(!installMessage.isEmpty())c.addView(ui.text(installMessage,12,
                    "failed".equals(installState)||"permissionNeeded".equals(installState)?MainActivity.ORANGE:MainActivity.MUTED));
            if(status.code==DownloadManager.STATUS_SUCCESSFUL)
                c.addView(ui.button("failed".equals(installState)?"Retry install":"Install",true,()->ui.installRecomp(record)));
            c.addView(ui.button(status.code==DownloadManager.STATUS_RUNNING||status.code==DownloadManager.STATUS_PENDING?"Cancel download":"Remove download",false,()->
                    new AlertDialog.Builder(ui).setTitle("Remove download?").setMessage("Deletes the downloaded APK, not the installed app.")
                            .setNegativeButton("Keep",null).setPositiveButton("Remove",(d,w)->ui.work("Removing download",()->{
                                downloads.remove(record);return "";
                            })).show()));
        }
    }
    private static String size(long bytes){return bytes<0?"Size unknown":String.format(Locale.ROOT,"%.1f MiB",bytes/(1024.0*1024.0));}
}
