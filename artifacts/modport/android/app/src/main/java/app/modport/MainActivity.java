package app.modport;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.database.Cursor;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Native Android frontend; no web server or WebView required. */
public final class MainActivity extends Activity {
    static final int NAVY = Color.rgb(29,33,55), PAPER = Color.rgb(244,240,232),
            ORANGE = Color.rgb(255,100,38), MUTED = Color.rgb(103,105,118),
            WHITE = Color.WHITE, LIME = Color.rgb(205,231,140);
    private static final int IMPORT_ZIP = 10, PICK_FOLDER = 11, PICK_ROM_FOLDER = 12;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ModStore store;
    private LinearLayout screen, content, catalogList;
    private String tab = "Home", query = "", filter = "all", packageFilter = "", pendingModId = "";
    private boolean busy = false, showAllApps = false;
    private final ArrayList<Game> games = new ArrayList<>();
    private AlertDialog progress;
    private AlertDialog detailDialog;
    private TextView progressLabel;
    private static final class Game {
        String title, pkg, version; boolean game;
        Game(String title, String pkg, String version, boolean game) {
            this.title=title; this.pkg=pkg; this.version=version; this.game=game;
        }
        @Override public String toString() { return title; }
    }
    interface Task { String run() throws Exception; }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(NAVY);
        if (saved != null) {
            pendingModId = saved.getString("pendingModId", "");
            tab = saved.getString("tab", "Home");
        }
        try {
            store = new ModStore(this);
            for (int i=0;i<store.installs().length();i++) {
                JSONObject record = store.installs().getJSONObject(i);
                if ("installing".equals(record.optString("status")))
                    record.put("status", "incomplete");
            }
            store.save();
            loadGames();
            render();
        } catch (Exception error) {
            TextView text = text("Modport could not open its local library.\n" +
                    error.getMessage() + "\nNo game files were changed.",20,NAVY);
            text.setPadding(dp(24),dp(40),dp(24),dp(24)); setContentView(text);
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("pendingModId",pendingModId); out.putString("tab",tab);
        super.onSaveInstanceState(out);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (!busy && store != null) render();
    }
    @Override public void onBackPressed() {
        if(busy)return;
        if(!tab.equals("Home"))navigate("Home");else super.onBackPressed();
    }
    @Override protected void onDestroy() {
        if (progress != null) progress.dismiss();
        worker.shutdown();
        super.onDestroy();
    }

    private void loadGames() {
        games.clear();
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        for (ResolveInfo resolved : pm.queryIntentActivities(intent, 0)) {
            ApplicationInfo app = resolved.activityInfo.applicationInfo;
            if (app.packageName.equals(getPackageName()) || !seen.add(app.packageName)) continue;
            try {
                PackageInfo pkg = pm.getPackageInfo(app.packageName,0);
                boolean game = app.category == ApplicationInfo.CATEGORY_GAME ||
                        (app.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
                games.add(new Game(app.loadLabel(pm).toString(),app.packageName,
                        pkg.versionName == null ? "unknown" : pkg.versionName,game));
            } catch (Exception ignored) { /* App may have been uninstalled during enumeration. */ }
        }
        games.sort(Comparator.comparing(g -> g.title.toLowerCase(Locale.ROOT)));
    }
    private Game game(String pkg) {
        for (Game item : games) if (item.pkg.equals(pkg)) return item;
        return null;
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    LinearLayout column() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1,-2)); return v;
    }
    private LinearLayout row() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1,-2)); return v;
    }
    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable bg = new GradientDrawable(); bg.setColor(color); bg.setCornerRadius(dp(radius)); return bg;
    }
    TextView text(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(0,dp(4),0,dp(5)); t.setLineSpacing(dp(2),1f); return t;
    }
    TextView heading(String value, int size, int color) {
        TextView t = text(value,size,color); t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t;
    }
    Button button(String value, boolean primary, Runnable action) {
        Button b = new Button(this); b.setText(value); b.setAllCaps(false); b.setTextSize(14);
        b.setTextColor(primary ? NAVY : NAVY);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD); b.setMinHeight(dp(48));
        b.setPadding(dp(16),dp(8),dp(16),dp(8)); b.setBackground(rounded(primary?ORANGE:Color.rgb(232,229,221),12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2,-2); lp.setMargins(0,dp(8),dp(8),dp(5)); b.setLayoutParams(lp);
        b.setOnClickListener(v -> { if (!busy) action.run(); }); return b;
    }
    LinearLayout card(LinearLayout parent) {
        LinearLayout c=column(); c.setPadding(dp(18),dp(14),dp(18),dp(16)); c.setBackground(rounded(WHITE,18));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(7),0,dp(7)); c.setLayoutParams(lp);
        parent.addView(c); return c;
    }
    void note(LinearLayout parent, String title, String body) {
        LinearLayout c=card(parent); c.setBackground(rounded(Color.rgb(232,235,218),16));
        c.addView(heading(title,16,NAVY)); c.addView(text(body,14,NAVY));
    }
    private void render() {
        screen=column(); screen.setBackgroundColor(PAPER);
        screen.setLayoutParams(new LinearLayout.LayoutParams(-1,-1));
        screen.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        LinearLayout header=row(); header.setPadding(dp(20),dp(8),dp(20),dp(8)); header.setBackgroundColor(NAVY);
        TextView brand=heading("modport",25,ORANGE);
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView badge=text("NOVA  /  ANDROID",11,PAPER); badge.setTypeface(Typeface.MONOSPACE); header.addView(badge);
        screen.addView(header);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        content=column(); content.setPadding(dp(22),dp(14),dp(22),dp(24));
        scroll.addView(content); screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=row(); nav.setPadding(dp(8),dp(4),dp(8),dp(4)); nav.setBackgroundColor(NAVY);
        for (String name : new String[]{"Home","Browse","Games","Library","Settings"}) {
            Button b=button(name,false,()->{tab=name;render();});
            boolean selected=tab.equals(name)||(tab.equals("ROMs")&&name.equals("Games"));
            b.setBackground(rounded(selected?ORANGE:NAVY,12));
            b.setTextColor(selected?NAVY:PAPER);
            b.setPadding(dp(4),0,dp(4),0); b.setTextSize(12); b.setSingleLine(true);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1); lp.setMargins(dp(3),0,dp(3),0); nav.addView(b,lp);
        }
        screen.addView(nav);
        setContentView(screen); screen.requestApplyInsets();
        switch(tab) {
            case "Home": new DashboardScreen(this,store).render(content); break;
            case "ROMs": new RomScreen(this,store).render(content); break;
            case "Games": renderGames(); break;
            case "Library": renderLibrary(); break;
            case "Settings": renderSettings(); break;
            default: renderBrowse();
        }
    }
    void navigate(String destination) {tab=destination;render();}
    void setTab(String destination) {tab=destination;}
    int gameCount() {int count=0;for(Game g:games)if(g.game)count++;return count;}

    void pickRomFolder() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try{startActivityForResult(intent,PICK_ROM_FOLDER);}
        catch(ActivityNotFoundException e){message("Folder picker unavailable","Install or enable Android’s Files app.");}
    }
    private void renderBrowse() {
        LinearLayout hero=card(content); hero.setBackground(rounded(NAVY,20));
        hero.addView(text("YOUR HANDHELD. YOUR RULES.",11,LIME));
        hero.addView(heading("Make the handheld yours.",30,PAPER));
        hero.addView(text("Browse mod sources, bring your ZIPs, and install files to folders you control. Runs entirely on your device.",15,PAPER));
        hero.addView(button("Import a mod ZIP",true,this::pickZip));
        content.addView(heading("Discover mods & themes",23,NAVY));
        content.addView(text("No fake listings. Connect a trusted Modport feed or import a real package.",13,MUTED));
        content.addView(button("Add catalog source",false,this::addSource));
        EditText search=new EditText(this); search.setSingleLine(true); search.setTextColor(NAVY);
        search.setHintTextColor(MUTED); search.setTextSize(16); search.setHint("Search titles, games, descriptions…"); search.setText(query);
        content.addView(search);
        LinearLayout chips=row();
        for (String kind:new String[]{"all","mod","theme"}) {
            String label=kind.equals("all")?"All":kind.equals("mod")?"Game mods":"Themes";
            Button b=button(label,filter.equals(kind),()->{filter=kind;render();}); chips.addView(b);
        }
        content.addView(chips);
        ArrayList<String> labels=new ArrayList<>(); labels.add("Every target app");
        for (Game g:games) labels.add(g.title);
        Spinner app=spinner(labels); int selected=0;
        for(int i=0;i<games.size();i++) if(games.get(i).pkg.equals(packageFilter)) selected=i+1;
        app.setSelection(selected);
        app.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> p) {}
            public void onItemSelected(AdapterView<?> p,View v,int position,long id) {
                packageFilter=position==0?"":games.get(position-1).pkg; fillCatalog();
            }
        });
        content.addView(app);
        catalogList=column(); content.addView(catalogList); fillCatalog();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) { query=s.toString();fillCatalog(); }
            public void afterTextChanged(Editable s) {}
        });
    }
    private void fillCatalog() {
        if(catalogList==null) return;
        catalogList.removeAllViews(); int count=0;
        String needle=query.toLowerCase(Locale.ROOT);
        for(int i=0;i<store.mods().length();i++) {
            JSONObject mod=store.mods().optJSONObject(i);
            if(!filter.equals("all")&&!filter.equals(mod.optString("type","mod"))) continue;
            if(!packageFilter.isEmpty()&&!packageFilter.equals(mod.optString("gamePackage"))) continue;
            String haystack=(mod.optString("title")+" "+mod.optString("description")+" "+mod.optString("gamePackage")).toLowerCase(Locale.ROOT);
            if(!haystack.contains(needle)) continue;
            modCard(catalogList,mod,false); count++;
        }
        if(count==0) note(catalogList,"Nothing here yet","Import a ZIP to start, or add a public HTTPS Modport catalog. If you used filters, try clearing them. Modport does not include copyrighted game files.");
    }
    private void modCard(LinearLayout parent,JSONObject mod,boolean library) {
        LinearLayout c=card(parent);
        String type=mod.optString("type","mod").equals("theme")?"LAUNCHER THEME":"GAME MOD";
        c.addView(text(type+"  /  "+mod.optString("version","local"),11,MUTED));
        c.addView(heading(mod.optString("title"),21,NAVY));
        Game g=game(mod.optString("gamePackage"));
        c.addView(text(g==null?"Target: "+mod.optString("gamePackage","Not assigned"):g.title+" · installed on device",13,MUTED));
        JSONObject installed=store.install(mod.optString("id"));
        c.addView(text(installed==null?(mod.has("archive")?"Package ready on device":"Available from source"):
                "File installation: "+installed.optString("status"),13,NAVY));
        c.addView(button("View mod",false,()->details(mod)));
        if(library&&installed!=null) {
            c.addView(button("Remove installed files",false,()->confirm("Remove this mod’s files?",
                    "Only files matching the installation receipt will be deleted. Changed or inaccessible files are preserved.",
                    ()->work("Removing mod files",()->new Installer(getContentResolver(),store)
                            .uninstall(installed,this::updateProgress)))));
        }
    }
    private void renderGames() {
        content.addView(heading("On your Nova",29,NAVY));
        content.addView(button("Scan & browse ROMs",true,()->navigate("ROMs")));
        content.addView(text("Real launchable apps detected by Android. Some games do not label themselves as games.",14,MUTED));
        LinearLayout controls=row();
        controls.addView(button(showAllApps?"Show games only":"Show all apps",false,()->{showAllApps=!showAllApps;render();}));
        controls.addView(button("Refresh",false,()->{loadGames();render();})); content.addView(controls);
        int count=0;
        for(Game g:games) {
            if(!showAllApps&&!g.game) continue;
            count++; LinearLayout c=card(content);
            c.addView(heading(g.title,20,NAVY));
            c.addView(text(g.pkg+"\nVersion "+g.version,12,MUTED));
            c.addView(button("Browse matching mods",true,()->{packageFilter=g.pkg;tab="Browse";render();}));
            c.addView(button("Open app",false,()->{
                Intent launch=getPackageManager().getLaunchIntentForPackage(g.pkg);
                if(launch!=null) try{startActivity(launch);}catch(Exception e){message("Could not open app",e.getMessage());}
                else message("App unavailable","Refresh the app list; this app may have been removed.");
            }));
        }
        if(count==0) note(content,"No games detected","Tap Show all apps to find games or launchers that do not declare the Android game category. Android only exposes apps with launcher entries.");
    }
    private void renderLibrary() {
        content.addView(heading("Your mod library",29,NAVY));
        content.addView(text("Downloaded packages and real file-installation receipts. Deploying files does not prove a game has loaded them.",14,MUTED));
        content.addView(button("Import a mod ZIP",true,this::pickZip));
        int count=0;
        for(int i=0;i<store.mods().length();i++) {
            JSONObject mod=store.mods().optJSONObject(i);
            if(!mod.has("archive")&&store.install(mod.optString("id"))==null) continue;
            count++;modCard(content,mod,true);
        }
        if(count==0) note(content,"Ready for your first mod","Import a trusted ZIP from device storage, or download one from a catalog source. No internet connection is needed for local installs.");
    }
    private void renderSettings() {
        content.addView(heading("Built for your Nova",29,NAVY));
        content.addView(button("Customize dashboard",true,()->new DashboardScreen(this,store).customize()));
        content.addView(button("Manage ROM scans",false,()->navigate("ROMs")));
        note(content,"Standalone Android app","No browser server, account, or desktop bridge is required. Game detection and installation happen on this device. This build has not been verified on physical Nova hardware.");
        note(content,"What installation supports","Additive ZIP file overlays only. You select the exact destination with Android’s folder picker. Existing files are never overwritten. APK patching, IPS/BPS patches, scripts, root access, protected Android/data folders, and automatic game activation are not supported.");
        note(content,"Safety & storage","Remote ZIPs require a SHA-256 checksum. Checksums detect changes, not malicious authors. Only use sources you trust. Keep game saves backed up separately. App-private downloaded packages and receipts are lost if you clear app storage or uninstall Modport; deployed game files are not automatically removed.");
        content.addView(heading("Catalog sources",21,NAVY));
        content.addView(button("Add source",true,this::addSource));
        JSONArray sources=store.sources();
        for(int i=0;i<sources.length();i++) {
            String source=sources.optString(i); LinearLayout c=card(content);
            c.addView(text(source,13,NAVY)); c.addView(button("Refresh catalog",false,()->loadSource(source)));
            c.addView(button("Forget source",false,()->confirm("Forget this source?",
                    "This removes the refresh address only. Cached listings and downloaded packages remain.",
                    ()->work("Forgetting source",()->{
                        for(int j=store.sources().length()-1;j>=0;j--) if(source.equals(store.sources().optString(j))) store.sources().remove(j);
                        store.save();return "Source forgotten. Cached entries are preserved.";
                    }))));
        }
        content.addView(text("Modport 0.2.0 · package app.modport\nCurrent device: "+Build.MANUFACTURER+" "+Build.MODEL+
                "\nAndroid "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")",12,MUTED));
    }
    Spinner spinner(List<String> items) {
        Spinner s=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,items) {
            @Override public View getView(int position,View convertView,ViewGroup parent) {
                View view=super.getView(position,convertView,parent);
                if(view instanceof TextView) ((TextView)view).setTextColor(NAVY);
                return view;
            }
        };
        s.setAdapter(adapter); s.setMinimumHeight(dp(48)); return s;
    }
    private LinearLayout dialogBody() {
        LinearLayout body=column(); body.setPadding(dp(22),dp(8),dp(22),dp(12)); return body;
    }
    private void details(JSONObject mod) {
        LinearLayout body=dialogBody();
        body.addView(text(mod.optString("description","Local ZIP package. Review the archive’s documentation and choose its intended game folder."),15,WHITE));
        String pkg=mod.optString("gamePackage"); Game target=game(pkg);
        body.addView(text("Target: "+(target==null?(pkg.isEmpty()?"Not assigned":pkg):target.title+"\n"+pkg)+
                "\nVersion: "+mod.optString("version","local"),13,LIME));
        body.addView(text(mod.optString("instructions","Choose the directory the game or launcher documents for file-based mods. The ZIP’s paths are copied relative to that directory, unchanged. Modport cannot infer where an arbitrary game expects its mods."),14,WHITE));
        if(mod.has("source")) {
            body.addView(text("Unverified author/source:\n"+mod.optString("source")+
                    "\nDownload:\n"+mod.optString("url")+"\nSHA-256:\n"+mod.optString("sha256"),11,LIME));
        }
        body.addView(button("Assign target app",false,()->assignTarget(mod)));
        body.addView(button("Set type: "+(mod.optString("type","mod").equals("theme")?"game mod":"theme"),false,()->work("Saving mod type",()->{
            mod.put("type",mod.optString("type","mod").equals("theme")?"mod":"theme");
            store.save();return "Mod type updated.";
        })));
        JSONObject installed=store.install(mod.optString("id"));
        if(installed!=null) {
            body.addView(text("Receipt: "+installed.optString("status")+"\nFolder: "+installed.optString("tree")+
                    "\nFiles: "+installed.optJSONArray("files").length(),12,LIME));
            if(!installed.optString("error").isEmpty()) body.addView(text(installed.optString("error"),13,WHITE));
        } else if(mod.has("archive")) {
            body.addView(text("Installs add new files only. No overwrites or script execution. Close the target game first.",13,LIME));
            body.addView(button("Install files…",true,()->chooseFolder(mod)));
        } else {
            body.addView(button("Download ZIP",true,()->confirm("Download from this source?",
                    "Only continue if you trust the author. The checksum is supplied by the same source and is not a safety certification.\n\n"+
                            mod.optString("url"),()->download(mod))));
        }
        if(installed==null) body.addView(button("Remove from library/catalog",false,()->confirm("Remove this entry?",
                "Deletes only this downloaded package and listing from Modport. It does not change any game files.",
                ()->work("Removing package",()->{
                    if(mod.has("archive")&&!store.archive(mod).delete()) throw new IOException("Could not delete the downloaded ZIP.");
                    for(int i=store.mods().length()-1;i>=0;i--) if(store.mods().optJSONObject(i).optString("id").equals(mod.optString("id"))) store.mods().remove(i);
                    store.save();return "Entry removed. Refreshing its source can restore a remote listing.";
                }))));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        detailDialog=new AlertDialog.Builder(this).setTitle(mod.optString("title")).setView(scroll).setNegativeButton("Close",null).show();
    }
    private void assignTarget(JSONObject mod) {
        if(store.install(mod.optString("id"))!=null) {message("Already installed","Remove this mod’s installed files before changing its target app.");return;}
        if(games.isEmpty()) {message("No visible apps","Refresh Games after installing your game or launcher.");return;}
        String[] names=new String[games.size()];
        for(int i=0;i<games.size();i++) names[i]=games.get(i).title+" · "+games.get(i).pkg;
        new AlertDialog.Builder(this).setTitle("Choose target app").setItems(names,(d,which)->{
            String pkg=games.get(which).pkg;
            work("Saving target app",()->{mod.put("gamePackage",pkg);store.save();return "Target saved. Open the mod again to install.";});
        }).setNegativeButton("Cancel",null).show();
    }
    void pickZip() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});
        try {startActivityForResult(intent,IMPORT_ZIP);}
        catch(ActivityNotFoundException e){message("File picker unavailable","Install or enable Android’s Files app.");}
    }
    private void chooseFolder(JSONObject mod) {
        String pkg=mod.optString("gamePackage");
        if(pkg.isEmpty()||game(pkg)==null) {message("Assign an installed target first","Tap Assign target app and select your installed game or launcher.");return;}
        confirm("Choose the game’s mod folder",
                "Close the game, then select its documented writable mods folder. ZIP paths are copied relative to that folder. Choosing the wrong folder will not activate the mod.\n\nAndroid/data and Android/obb are protected on recent Android versions. Modport does not bypass this restriction.",
                ()->{
                    pendingModId=mod.optString("id");
                    Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                    try{startActivityForResult(intent,PICK_FOLDER);}
                    catch(ActivityNotFoundException e){message("Folder picker unavailable","Install or enable Android’s Files app.");}
                });
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null) return;
        Uri uri=data.getData();
        if(request==PICK_ROM_FOLDER) {
            if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0) {
                message("Read access not granted","Choose a folder Android allows Modport to read.");return;
            }
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            catch(SecurityException e){message("Folder permission unavailable","Android did not grant persistent read access. Choose the folder again.");return;}
            work("Scanning ROM folder",()->{
                JSONObject scan=new RomScanner(getContentResolver()).scan(uri,this::updateProgress);
                store.putRomRoot(scan);tab="ROMs";
                return "Found "+scan.getJSONArray("roms").length()+" matching files. "+
                        (scan.optBoolean("limited")||scan.optInt("warnings")>0?"This scan is partial; see its warning on the ROM screen. ":"")+
                        "No ROM files were opened, moved, or modified. Archives are listed without inspecting their contents.";
            });
        } else if(request==IMPORT_ZIP) {
            String display="Imported mod";
            try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null)) {
                if(c!=null&&c.moveToFirst()&&c.getString(0)!=null) display=c.getString(0).replaceFirst("(?i)\\.zip$","");
            } catch(Exception ignored) {}
            final String title=display;
            work("Importing and inspecting ZIP",()->{
                String id=UUID.randomUUID().toString(); File file=new File(store.packages,id+".zip");
                try {
                    try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)) {
                        if(in==null) throw new IOException("Could not open the selected file.");
                        byte[] buffer=new byte[32768];long size=0;int n;
                        while((n=in.read(buffer))!=-1){size+=n;if(size>ArchiveInspector.MAX_TOTAL)throw new IOException("ZIP exceeds 256 MiB.");out.write(buffer,0,n);}
                    }
                    List<ArchiveInspector.Entry> entries=ArchiveInspector.inspect(file);
                    JSONObject mod=new JSONObject().put("id",id).put("title",title).put("version","local")
                            .put("type","mod").put("archive",file.getName()).put("gamePackage","")
                            .put("description","Imported from your device. "+entries.size()+" validated files. Compatibility has not been verified.");
                    store.putMod(mod);
                }catch(Exception e){file.delete();throw e;}
                tab="Library";return "ZIP imported and validated. Open the mod, assign its target app, then choose Install files.";
            });
        } else if(request==PICK_FOLDER) {
            JSONObject mod=store.mod(pendingModId); pendingModId="";
            if(mod==null){message("Mod unavailable","Open the mod again and choose its destination.");return;}
            int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if((flags&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0) {message("Write access not granted","Choose a folder Android allows you to write to.");return;}
            try{getContentResolver().takePersistableUriPermission(uri,flags);}
            catch(SecurityException e){message("Folder permission unavailable","Android did not grant persistent access. Choose another folder.");return;}
            work("Installing mod files",()->{
                new Installer(getContentResolver(),store).install(mod,uri,this::updateProgress);
                tab="Library";return "Files installed and verified. Restart the game and follow the author’s activation instructions. Game compatibility is not automatically verified.";
            });
        }
    }
    private void addSource() {
        EditText url=new EditText(this);url.setHint("https://your-source.example/catalog.json");
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        url.setSingleLine(true);
        LinearLayout body=dialogBody();
        body.addView(text("Add a trusted public Modport JSON catalog (formatVersion 1). No accounts or keys are needed. Generic Nexus, GitHub, or mod-page URLs are not catalog feeds.",14,WHITE));body.addView(url);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Add catalog source").setView(body)
                .setNegativeButton("Cancel",null).setPositiveButton("Load source",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String raw=url.getText().toString().trim();
            try {ModRepository.https(raw);dialog.dismiss();loadSource(raw);}
            catch(Exception e){url.setError(e.getMessage());}
        }));dialog.show();
    }
    private void loadSource(String source) {
        work("Loading catalog",()->{
            List<JSONObject> incoming=ModRepository.load(source);
            for(JSONObject next:incoming) {
                JSONObject existing=store.mod(next.getString("id"));
                // A downloaded archive is pinned to its metadata and checksum until explicitly removed.
                if(existing!=null&&(existing.has("archive")||store.install(existing.optString("id"))!=null)) continue;
                store.putMod(next);
            }
            boolean exists=false;
            for(int i=0;i<store.sources().length();i++) if(source.equals(store.sources().optString(i))) exists=true;
            if(!exists) store.sources().put(source);
            store.save();tab="Browse";
            return "Loaded "+incoming.size()+" listings. Source-provided compatibility is not verified. Downloaded versions remain pinned.";
        });
    }
    private void download(JSONObject mod) {
        work("Downloading and verifying ZIP",()->{
            String id=UUID.randomUUID().toString();File file=new File(store.packages,id+".zip");
            try {
                String actual;
                try(OutputStream out=new FileOutputStream(file)) {actual=ModRepository.transfer(mod.getString("url"),out,ArchiveInspector.MAX_TOTAL);}
                if(!actual.equals(mod.getString("sha256"))) throw new IOException("SHA-256 mismatch. The downloaded package was rejected.");
                ArchiveInspector.inspect(file);
                mod.put("archive",file.getName());store.save();tab="Library";
                return "ZIP downloaded, checksum matched, and archive inspected. Open it from Library to install.";
            } catch(Exception e){file.delete();mod.remove("archive");throw e;}
        });
    }
    void updateProgress(String value) {
        runOnUiThread(()->{if(progressLabel!=null&&!isFinishing()&&!isDestroyed())progressLabel.setText(value);});
    }
    void work(String title,Task task) {
        if(busy) return;
        // Dismiss details/dialogs before showing a blocking operation.
        if(detailDialog!=null) {detailDialog.dismiss();detailDialog=null;}
        busy=true;
        progressLabel=text("Please wait. Do not close Modport during file operations.",15,WHITE);
        progressLabel.setPadding(dp(24),dp(16),dp(24),dp(24));
        progress=new AlertDialog.Builder(this).setTitle(title).setView(progressLabel).setCancelable(false).create();
        progress.show();
        worker.execute(()->{
            String result;boolean ok;
            try{result=task.run();ok=true;}catch(Exception error){result=error.getMessage()==null?error.toString():error.getMessage();ok=false;}
            final String finalResult=result;final boolean success=ok;
            runOnUiThread(()->{
                busy=false;
                if(isFinishing()||isDestroyed()) return;
                if(progress!=null)progress.dismiss();progress=null;progressLabel=null;
                render();message(success?"Done":"Could not complete operation",finalResult);
            });
        });
    }
    private void confirm(String title,String body,Runnable action) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(body)
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->action.run()).show();
    }
    private void message(String title,String body) {
        if(!isFinishing()&&!isDestroyed())
            new AlertDialog.Builder(this).setTitle(title).setMessage(body).setPositiveButton("OK",null).show();
    }
}
