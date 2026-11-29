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
    // A handheld-library palette: night-sky ink, smoked slate, and brass.
    static final int NAVY = Color.rgb(13,19,26), ORANGE = Color.rgb(255,126,58),
            WHITE = Color.rgb(239,235,222), LIME = Color.rgb(226,171,104);
    static int PAPER = Color.rgb(15,21,28), MUTED = Color.rgb(153,165,171),
            SURFACE = Color.rgb(27,36,45), INK = Color.rgb(235,235,226),
            DEEP = Color.rgb(25,35,44), LINE = Color.rgb(55,68,78);
    private static final int IMPORT_ZIP = 10, PICK_FOLDER = 11, PICK_ROM_FOLDER = 12, PICK_ROM_ART=13;
    private String pendingRomArtwork="";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ModStore store;
    private RecompAutoInstaller autoInstaller;
    private AppUninstaller appUninstaller;
    private LinearLayout screen, content, catalogList;
    private BottomNavigation bottomNavigation;
    private RecompScreen currentRecomps;
    private Bundle browserSession,homeShelfSession,emulatorShelfSession;
    private String tab = "Home", query = "", filter = "all", packageFilter = "", pendingModId = "";
    private boolean hasResumed;
    private boolean busy = false, recompLoadAttempted = false;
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

    @Override protected void attachBaseContext(Context base) {
        android.content.res.Configuration config=new android.content.res.Configuration(base.getResources().getConfiguration());
        config.setLocale(Locale.ENGLISH);
        config.setLocales(new android.os.LocaleList(Locale.ENGLISH));
        config.setLayoutDirection(Locale.ENGLISH);
        super.attachBaseContext(base.createConfigurationContext(config));
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(NAVY);
        // Static helper palette is reset before state restoration; a previous
        // activity instance may have been using light appearance.
        applyAppearance();
        if (saved != null) {
            pendingRomArtwork=saved.getString("pendingRomArtwork","");
            pendingModId=saved.getString("pendingModId","");
            if(saved.getBoolean("statixSession",false)){
                String page=destination(saved.getString("activePage","Home"));
                tab=Arrays.asList(BottomNavigation.PAGES).contains(page)?page:"Home";
                browserSession=saved.getBundle("browserSession");homeShelfSession=saved.getBundle("homeShelfSession");
                emulatorShelfSession=saved.getBundle("emulatorShelfSession");
            }
        }
        try {
            store=new ModStore(this);
            appUninstaller=new AppUninstaller(this,store,saved==null?"":saved.getString("pendingUninstall",""));
            applyAppearance();
            for (int i=0;i<store.installs().length();i++) {
                JSONObject record = store.installs().getJSONObject(i);
                if ("installing".equals(record.optString("status")))
                    record.put("status", "incomplete");
            }
            store.save();
            loadGames();
            render();
            autoInstaller=new RecompAutoInstaller(this,store);
        } catch (Exception error) {
            TextView text = text("Could not open the library.\n" + error.getMessage(),20,INK);
            text.setPadding(dp(24),dp(40),dp(24),dp(24)); setContentView(text);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        boolean removed=appUninstaller!=null&&appUninstaller.reconcile();
        if((hasResumed||removed)&&store!=null&&!busy){
            String before=installedGameApps().toString();
            loadGames();
            if(removed||!before.equals(installedGameApps().toString()))render();
            else if(currentRecomps!=null)currentRecomps.refreshInstalledPackages();
        }
        hasResumed=true;
        if(autoInstaller!=null)autoInstaller.resume();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(focused&&store!=null&&!busy){
            if(appUninstaller!=null&&appUninstaller.reconcile())refreshGameLibrary();
            maybeRefreshRecomps();
        }
    }
    @Override protected void onPause() {
        captureViewSession();
        if(autoInstaller!=null)autoInstaller.pause();
        super.onPause();
    }
    void installRecomp(JSONObject record) {
        if(autoInstaller!=null)autoInstaller.request(record);
        else showError("The installer is not ready. Reopen Statix and try again.");
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        captureViewSession();out.putBoolean("statixSession",true);out.putString("activePage",tab);
        out.putBundle("browserSession",browserSession);out.putBundle("homeShelfSession",homeShelfSession);
        out.putBundle("emulatorShelfSession",emulatorShelfSession);
        out.putString("pendingRomArtwork",pendingRomArtwork);
        out.putString("pendingModId",pendingModId);
        if(appUninstaller!=null)out.putString("pendingUninstall",appUninstaller.pendingPackage());
        super.onSaveInstanceState(out);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (!busy && store != null) render();
    }
    @Override public void onBackPressed() {
        if(busy)return;
        View controls=findViewById(android.R.id.content).findViewWithTag("recompChromeToggle");
        if("Recomps".equals(tab)&&controls!=null&&controls.isSelected()){controls.performClick();return;}
        if(!tab.equals("Home"))navigate("Home");else super.onBackPressed();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(store!=null&&(event.getKeyCode()==KeyEvent.KEYCODE_BUTTON_L1||event.getKeyCode()==KeyEvent.KEYCODE_BUTTON_R1)){
            if(!busy&&event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                int index=Arrays.asList(BottomNavigation.PAGES).indexOf(tab);
                if(index<0)index=0;
                int direction=event.getKeyCode()==KeyEvent.KEYCODE_BUTTON_R1?1:-1;
                navigate(BottomNavigation.PAGES[Math.floorMod(index+direction,BottomNavigation.PAGES.length)]);
            }
            return true;
        }
        if("Recomps".equals(tab)&&(event.getKeyCode()==KeyEvent.KEYCODE_BUTTON_START||event.getKeyCode()==KeyEvent.KEYCODE_MENU)){
            View root=findViewById(android.R.id.content);
            View controls=root==null?null:root.findViewWithTag("recompChromeToggle");
            if(controls!=null){
                if(event.getAction()==KeyEvent.ACTION_UP)controls.performClick();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected void onDestroy() {
        if(autoInstaller!=null)autoInstaller.close();
        if (progress != null) progress.dismiss();
        worker.shutdown();
        super.onDestroy();
    }

    private void loadGames() {
        games.clear();
        Set<String> knownGames=new HashSet<>();
        for(JSONArray records:new JSONArray[]{store.recomps(),store.recompDownloads()})
            for(int i=0;i<records.length();i++){
                JSONObject record=records.optJSONObject(i);
                if(record!=null&&!record.optString("package").isEmpty())knownGames.add(record.optString("package"));
            }
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        for (ResolveInfo resolved : pm.queryIntentActivities(intent, 0)) {
            ApplicationInfo app = resolved.activityInfo.applicationInfo;
            if (app.packageName.equals(getPackageName()) || !seen.add(app.packageName)) continue;
            try {
                PackageInfo pkg = pm.getPackageInfo(app.packageName,0);
                boolean game = knownGames.contains(app.packageName)||app.category == ApplicationInfo.CATEGORY_GAME ||
                        (app.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
                games.add(new Game(englishAppTitle(app.packageName,app.loadLabel(pm).toString()),app.packageName,
                        pkg.versionName == null ? "unknown" : pkg.versionName,game));
            } catch (Exception ignored) { /* App may have been uninstalled during enumeration. */ }
        }
        games.sort(Comparator.comparing(g -> g.title.toLowerCase(Locale.ROOT)));
    }
    private String englishAppTitle(String pkg,String fallback) {
        for(JSONArray records:new JSONArray[]{store.recomps(),store.recompDownloads()})
            for(int i=0;i<records.length();i++){
                JSONObject entry=records.optJSONObject(i);
                if(entry!=null&&pkg.equals(entry.optString("package"))&&!entry.optString("name").isEmpty())
                    return EnglishCatalog.title(entry,entry.optString("name"));
            }
        return EnglishCatalog.text(fallback);
    }
    private Game game(String pkg) {
        for (Game item : games) if (item.pkg.equals(pkg)) return item;
        return null;
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    void applyAppearance() {
        boolean light = isLightAppearance();
        if (light) {
            PAPER=Color.rgb(231,234,229); SURFACE=Color.rgb(246,245,238);
            INK=Color.rgb(34,43,49); MUTED=Color.rgb(94,106,109);
            LINE=Color.rgb(203,208,201); DEEP=Color.rgb(34,47,56);
        } else {
            PAPER=Color.rgb(15,21,28); SURFACE=Color.rgb(27,36,45);
            INK=Color.rgb(235,235,226); MUTED=Color.rgb(153,165,171);
            LINE=Color.rgb(55,68,78); DEEP=Color.rgb(25,35,44);
        }
        if (getWindow()!=null) {
            getWindow().setStatusBarColor(NAVY);
            getWindow().setNavigationBarColor(NAVY);
        }
    }
    boolean isLightAppearance() {
        return store!=null && "light".equalsIgnoreCase(store.state.optString("appearance","dark"));
    }
    int dpSize(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    LinearLayout column() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1,-2)); return v;
    }
    LinearLayout row() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1,-2)); return v;
    }
    GradientDrawable rounded(int color, int radius) {
        GradientDrawable bg = new GradientDrawable(); bg.setColor(color); bg.setCornerRadius(dp(radius)); return bg;
    }
    TextView text(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(0,dp(3),0,dp(4)); t.setLineSpacing(dp(2),1f);
        t.setFocusable(false); return t;
    }
    TextView heading(String value, int size, int color) {
        TextView t = text(value,size,color); t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); return t;
    }
    Button button(String value, boolean primary, Runnable action) {
        Button b = new Button(this); b.setText(value); b.setAllCaps(false); b.setTextSize(14);
        b.setTextColor(primary ? NAVY : INK);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); b.setMinHeight(dp(42));
        int secondary=isLightAppearance()?Color.rgb(224,228,220):Color.rgb(37,48,58);
        b.setPadding(dp(14),dp(6),dp(14),dp(6)); b.setBackground(rounded(primary?ORANGE:secondary,9));
        b.setFocusable(true); b.setFocusableInTouchMode(false);
        b.setOnFocusChangeListener((v,focused)->{
            GradientDrawable state=rounded(primary?ORANGE:secondary,9);
            if(focused)state.setStroke(dp(2),primary?NAVY:ORANGE);
            v.setBackground(state); b.setTextColor(primary?NAVY:INK);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2,-2); lp.setMargins(0,dp(4),dp(7),dp(4)); b.setLayoutParams(lp);
        b.setOnClickListener(v -> { if (!busy) action.run(); }); return b;
    }
    LinearLayout card(LinearLayout parent) {
         LinearLayout c=column(); c.setPadding(dp(14),dp(11),dp(14),dp(12)); c.setBackground(rounded(SURFACE,12));
         LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(5),0,dp(5)); c.setLayoutParams(lp);
        parent.addView(c); return c;
    }
    void note(LinearLayout parent, String title, String body) {
         LinearLayout c=card(parent); c.setBackground(rounded(isLightAppearance()?Color.rgb(215,231,214):Color.rgb(37,57,54),14));
         c.addView(heading(title,16,INK)); c.addView(text(body,14,INK));
    }
    private void captureViewSession(){
        if(currentRecomps!=null)browserSession=currentRecomps.saveSession();
        View root=findViewById(android.R.id.content);
        HorizontalGameShelf home=root==null?null:root.findViewWithTag("installedShelf");
        if(home!=null)homeShelfSession=home.saveSession();
        HorizontalGameShelf emulators=root==null?null:root.findViewWithTag("emulatorShelf");
        if(emulators!=null)emulatorShelfSession=emulators.saveSession();
    }
    private void render() {
         captureViewSession();currentRecomps=null;
         tab=destination(tab);
         applyAppearance();
         screen=column(); screen.setBackgroundColor(PAPER);
        screen.setLayoutParams(new LinearLayout.LayoutParams(-1,-1));
        screen.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        if("Recomps".equals(tab)){
            content=column();
            screen.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        }else{
        LinearLayout header=row(); header.setPadding(dp(18),dp(2),dp(16),dp(2)); header.setBackgroundColor(NAVY);
        LinearLayout brand=AppIcons.row(this,"STATIX",getPackageName(),19,WHITE);
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView badge=text("POCKET LIBRARY",10,MUTED); badge.setTypeface(Typeface.MONOSPACE); header.addView(badge);
        screen.addView(header);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        content=column(); content.setPadding(dp(22),dp(13),dp(22),dp(20));
        scroll.addView(content); screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        }
        if(bottomNavigation==null)bottomNavigation=new BottomNavigation(this);
        if(bottomNavigation.getParent()!=null)((ViewGroup)bottomNavigation.getParent()).removeView(bottomNavigation);
        bottomNavigation.setVisibility(View.VISIBLE);bottomNavigation.setAlpha(1);
        bottomNavigation.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(54)));screen.addView(bottomNavigation);
        setContentView(screen); screen.requestApplyInsets();
        bottomNavigation.select(tab);
        switch(tab) {
            case "Home":
                new DashboardScreen(this,store).render(content);
                HorizontalGameShelf installed=content.findViewWithTag("installedShelf");
                if(installed!=null)installed.restoreSession(homeShelfSession);
                break;
            case "Recomps":
                currentRecomps=new RecompScreen(this,store);currentRecomps.restoreSession(browserSession);
                currentRecomps.render(content);break;
             case "Emulators":
                 new EmulatorsScreen(this,store).render(content);
                 HorizontalGameShelf emulators=content.findViewWithTag("emulatorShelf");
                 if(emulators!=null)emulators.restoreSession(emulatorShelfSession);
                 break;
             case "Downloads": new RecompScreen(this,store).renderDownloads(content); break;
            case "Library": renderLibrary(); break;
            case "Settings": renderSettings(); break;
             case "Browse": renderBrowse(); break;
             default: renderBrowse();
        }
        maybeRefreshRecomps();
    }
    private void maybeRefreshRecomps() {
        if(!"Recomps".equals(tab)||recompLoadAttempted||store==null||busy||!hasWindowFocus())return;
        recompLoadAttempted=true;
        JSONArray entries=store.recomps();
        boolean allLackArtwork=true;
        for(int i=0;i<entries.length();i++) {
            JSONObject entry=entries.optJSONObject(i);
            if(entry!=null&&entry.optJSONObject("art")!=null){allLackArtwork=false;break;}
        }
        JSONObject first=entries.optJSONObject(0);
        boolean lacksBrowseData=first!=null&&(!first.has("downloads")||!first.has("addedAt"));
        if(entries.length()==0||allLackArtwork||lacksBrowseData||store.state.optInt("catalogVersion")<1)RecompScreen.refresh(this,store);
    }
    void navigate(String destination) {
        String next=destination(destination);
        if("Recomps".equals(next)&&!"Recomps".equals(tab)&&browserSession!=null){
            browserSession=new Bundle(browserSession);browserSession.remove("shelf");browserSession.remove("selectedGame");
        }
        tab=next;render();
    }
    private String destination(String page){return "ROMs".equals(page)?"Emulators":"Games".equals(page)?"Home":page;}
    void setTab(String destination) {tab=destination(destination);}
    String currentTab() {return tab;}
    Set<String> installedPackages() {
        Set<String> packages=new HashSet<>();
        for(Game game:games)packages.add(game.pkg);
        for(PackageInfo info:getPackageManager().getInstalledPackages(0))packages.add(info.packageName);
        return packages;
    }
    boolean isWorking() {return busy;}
    void showError(String error) {message("Could not complete",error);}
    private boolean isHomeGame(Game game){return game.game&&!Emulation.isEmulator(game.pkg,store.emulators());}
    int gameCount() {int count=0;for(Game g:games)if(isHomeGame(g))count++;return count;}
    JSONArray installedGameApps(){
        JSONArray result=new JSONArray();
        for(Game game:games)if(isHomeGame(game))try{
            result.put(new JSONObject().put("name",game.title).put("package",game.pkg).put("version",game.version));
        }catch(JSONException impossible){throw new IllegalStateException(impossible);}
        return result;
    }
    void refreshGameLibrary(){loadGames();render();}
    void uninstallApp(String pkg){
        if(appUninstaller!=null)appUninstaller.request(pkg);
        else showError("The app list is not ready. Reopen Statix and try again.");
    }
    void installedAppOptions(String pkg,String name){
        new AlertDialog.Builder(this).setTitle(name)
                .setItems(new String[]{"Open","Uninstall app"},(dialog,index)->{
                    if(index==0)openInstalledGame(pkg);else uninstallApp(pkg);
                }).setNegativeButton("Cancel",null).show();
    }
    void manageInstalledGames(){
        JSONArray installed=installedGameApps();
        ArrayList<String> names=new ArrayList<>(),packages=new ArrayList<>();
        for(int i=0;i<installed.length();i++){
            names.add(installed.optJSONObject(i).optString("name"));
            packages.add(installed.optJSONObject(i).optString("package"));
        }
        if(names.isEmpty()){message("Installed","No installed games.");return;}
        new AlertDialog.Builder(this).setTitle("Manage games")
                .setAdapter(AppIcons.adapter(this,names,packages,WHITE),
                        (dialog,index)->installedAppOptions(packages.get(index),names.get(index)))
                .setNegativeButton("Cancel",null).show();
    }
    void openInstalledGame(String pkg){
        Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);
        if(launch==null){message("Could not open game","The app is no longer available. Refresh your library.");return;}
        try{startActivity(launch);}catch(Exception error){message("Could not open game",error.getMessage());}
    }

    void pickRomFolder() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try{startActivityForResult(intent,PICK_ROM_FOLDER);}
        catch(ActivityNotFoundException e){message("Folder picker unavailable","Install or enable Android’s Files app.");}
    }
    void pickRomArtwork(JSONObject rom){
        pendingRomArtwork=rom.optString("uri");
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(intent,PICK_ROM_ART);}
        catch(ActivityNotFoundException unavailable){message("Image picker unavailable","Enable Android’s Files app.");}
    }
    private void renderBrowse() {
        LinearLayout hero=card(content); hero.setBackground(rounded(DEEP,18));
        hero.addView(text("YOUR LIBRARY · MODS",11,LIME));
        hero.addView(heading("Mods & themes",28,WHITE));
        hero.addView(text("Browse your sources, or bring a ZIP from device storage.",14,WHITE));
        hero.addView(button("Import a mod ZIP",true,this::pickZip));
        content.addView(button("Browse ports & recomps",false,()->navigate("Recomps")));
        content.addView(heading("Browse mods & themes",23,INK));
        content.addView(button("Add catalog source",false,this::addSource));
        EditText search=new EditText(this); search.setSingleLine(true); search.setTextColor(INK);
        search.setHintTextColor(MUTED); search.setTextSize(16); search.setHint("Search titles, games, descriptions…"); search.setText(query);
        search.setPadding(dp(12),dp(8),dp(12),dp(8));search.setBackground(rounded(SURFACE,10));
        content.addView(search);
        LinearLayout chips=row();
        for (String kind:new String[]{"all","mod","theme"}) {
            String label=kind.equals("all")?"All":kind.equals("mod")?"Game mods":"Themes";
            Button b=button(label,filter.equals(kind),()->{filter=kind;render();}); chips.addView(b);
        }
        content.addView(chips);
        ArrayList<String> labels=new ArrayList<>(),packages=new ArrayList<>(); labels.add("All apps");packages.add("");
        for (Game g:games) {labels.add(g.title);packages.add(g.pkg);}
        Spinner app=new Spinner(this);app.setAdapter(AppIcons.adapter(this,labels,packages,INK));app.setMinimumHeight(dp(48));int selected=0;
        for(int i=0;i<games.size();i++) if(games.get(i).pkg.equals(packageFilter)) selected=i+1;
        app.setSelection(selected);
        app.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> p) {}
            public void onItemSelected(AdapterView<?> p,View v,int position,long id) {
                packageFilter=position==0?"":games.get(position-1).pkg; fillCatalog();
            }
        });
        app.setBackground(rounded(SURFACE,10));content.addView(app);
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
        if(count==0) note(catalogList,"No mods found","Import a ZIP, add a mod source, or change your filters.");
    }
    private void modCard(LinearLayout parent,JSONObject mod,boolean library) {
        LinearLayout c=card(parent);
        String type=mod.optString("type","mod").equals("theme")?"LAUNCHER THEME":"GAME MOD";
        c.addView(text(type+"  /  "+mod.optString("version","local"),11,MUTED));
        c.addView(heading(mod.optString("title"),21,INK));
        Game g=game(mod.optString("gamePackage"));
        if(g==null)c.addView(text("App: "+mod.optString("gamePackage","Not assigned"),13,MUTED));
        else c.addView(AppIcons.row(this,g.title,g.pkg,15,MUTED));
        JSONObject installed=store.install(mod.optString("id"));
        c.addView(text(installed==null?(mod.has("archive")?"Package ready on device":"Available from source"):
                "File installation: "+installed.optString("status"),13,INK));
        c.addView(button("View mod",false,()->details(mod)));
        if(library&&installed!=null) {
            c.addView(button("Remove installed files",false,()->confirm("Remove this mod’s files?",
                    "Only files matching the installation receipt will be deleted. Changed or inaccessible files are preserved.",
                    ()->work("Removing mod files",()->new Installer(getContentResolver(),store)
                            .uninstall(installed,this::updateProgress)))));
        }
    }
    private void renderLibrary() {
        content.addView(heading("Previous mod library",29,INK));
        content.addView(button("Import a mod ZIP",true,this::pickZip));
        int count=0;
        for(int i=0;i<store.mods().length();i++) {
            JSONObject mod=store.mods().optJSONObject(i);
            if(!mod.has("archive")&&store.install(mod.optString("id"))==null) continue;
            count++;modCard(content,mod,true);
        }
        if(count==0) note(content,"No mods yet","Import a ZIP or download one from a mod source.");
    }
    private void renderSettings() {
        content.addView(heading("Settings",27,INK));
        LinearLayout personal=card(content);
        personal.addView(heading("Your library",17,INK));
        personal.addView(text("Choose what appears on Home.",13,MUTED));
        personal.addView(button("Customize dashboard",false,()->new DashboardScreen(this,store).customize()));
        personal.addView(button("Browse Recomps",false,()->navigate("Recomps")));
        content.addView(heading("Appearance",18,INK));
        Spinner appearance=spinner(Arrays.asList("Dark","Light"));
        appearance.setSelection(isLightAppearance()?1:0);
        appearance.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            private String previous=isLightAppearance()?"Light":"Dark";
            public void onNothingSelected(AdapterView<?> p) {}
            public void onItemSelected(AdapterView<?> p,View v,int position,long id) {
                String next=position==1?"light":"dark";
                if(next.equals(previous.toLowerCase(Locale.ROOT)))return;
                previous=position==1?"Light":"Dark";
                String prior=store.state.optString("appearance","dark");
                try {store.state.put("appearance",next);store.save();applyAppearance();render();}
                catch(Exception e) {
                    try {store.state.put("appearance",prior);} catch(JSONException ignored) {}
                    applyAppearance();message("Could not save appearance",e.getMessage());render();
                }
            }
        });
        content.addView(appearance);
        content.addView(heading("Recomp artwork",18,INK));
        Switch showUnavailable=new Switch(this);showUnavailable.setTag("showUnavailableArtwork");
        showUnavailable.setText("Show recomps with missing or broken artwork");
        showUnavailable.setTextColor(INK);showUnavailable.setTextSize(14);
        showUnavailable.setPadding(0,dp(12),0,dp(12));showUnavailable.setMinHeight(dp(52));
        showUnavailable.setChecked(store.showUnavailableArtwork());
        showUnavailable.setOnCheckedChangeListener((control,enabled)->{
            boolean previous=store.showUnavailableArtwork();
            try{store.state.put("showUnavailableArtwork",enabled);store.save();}
            catch(Exception error){
                try{store.state.put("showUnavailableArtwork",previous);}catch(JSONException ignored){}
                render();message("Could not save artwork setting",error.getMessage());
            }
        });
        content.addView(showUnavailable);
        CatalogSources.settings(this,content,store);
        note(content,"Recomps & emulation","Statix does not bundle game files or emulator cores.");
        content.addView(button("Manage emulators",false,()->navigate("Emulators")));
        content.addView(button("Previous mod library & receipts",false,()->navigate("Library")));
        note(content,"Your data","Clearing app data removes saved folders, downloads and preferences. ROM files remain in their original locations.");
        content.addView(text("Statix 0.8.15\n"+Build.MANUFACTURER+" "+Build.MODEL+
                "\nAndroid "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")",12,MUTED));
    }
    Spinner spinner(List<String> items) {
        Spinner s=new Spinner(this,Spinner.MODE_DIALOG);
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,items) {
            private void style(View view,int position,ViewGroup parent,boolean chooser) {
                if(!(view instanceof TextView))return;
                TextView text=(TextView)view;
                text.setTextColor(chooser?WHITE:INK);text.setTextSize(chooser?16:14);
                text.setPadding(chooser?dp(18):dp(12),chooser?dp(13):dp(8),chooser?dp(18):dp(38),chooser?dp(13):dp(8));
                text.setSingleLine(true);text.setEllipsize(android.text.TextUtils.TruncateAt.END);
                if(chooser) {
                    boolean selected=position==s.getSelectedItemPosition();
                    text.setText((selected?"✓  ":"  ")+items.get(position));
                    android.graphics.drawable.StateListDrawable rowState=new android.graphics.drawable.StateListDrawable();
                    rowState.addState(new int[]{android.R.attr.state_activated},
                            new android.graphics.drawable.ColorDrawable(Color.rgb(55,68,78)));
                    rowState.addState(new int[]{android.R.attr.state_checked},
                            new android.graphics.drawable.ColorDrawable(Color.rgb(55,68,78)));
                    rowState.addState(new int[]{android.R.attr.state_selected},
                            new android.graphics.drawable.ColorDrawable(Color.rgb(55,68,78)));
                    rowState.addState(new int[]{},new android.graphics.drawable.ColorDrawable(NAVY));
                    text.setBackground(rowState);text.setMinHeight(dp(48));
                }
            }
            @Override public View getView(int position,View convertView,ViewGroup parent) {
                View view=super.getView(position,convertView,parent);
                style(view,position,parent,parent instanceof ListView);
                return view;
            }
            @Override public View getDropDownView(int position,View convertView,ViewGroup parent) {
                View view=super.getDropDownView(position,convertView,parent);
                style(view,position,parent,true);
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(adapter);s.setMinimumHeight(dp(48));
        String field="Select an option";
        if(items.contains("All systems"))field="System";
        else if(items.contains("Dark")&&items.contains("Light"))field="Appearance";
        s.setPrompt(field);s.setContentDescription(field);
        s.setBackground(new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(android.graphics.Canvas canvas) {
                android.graphics.Rect b=getBounds();float r=dp(10);
                paint.setColor(SURFACE);canvas.drawRoundRect(b.left,b.top,b.right,b.bottom,r,r,paint);
                boolean focused=s.hasFocus();
                paint.setColor(focused?ORANGE:LINE);paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(dp(focused?2:1));
                float inset=dpSize(focused?1:0.5f);
                canvas.drawRoundRect(b.left+inset,b.top+inset,b.right-inset,b.bottom-inset,r,r,paint);
                paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(INK);
                float x=b.right-dp(17),y=b.centerY();
                android.graphics.Path arrow=new android.graphics.Path();arrow.moveTo(x-dp(5),y-dp(2));
                arrow.lineTo(x+dp(5),y-dp(2));arrow.lineTo(x,y+dp(3));arrow.close();canvas.drawPath(arrow,paint);
            }
            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(android.graphics.ColorFilter filter) {}
            @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
        });
        s.setPopupBackgroundDrawable(rounded(SURFACE,12));
        s.setOnFocusChangeListener((view,focused)->{
            android.graphics.drawable.Drawable background=view.getBackground();
            if(background!=null)background.invalidateSelf();
            view.invalidate();
        });
        return s;
    }
    private LinearLayout dialogBody() {
        LinearLayout body=column(); body.setPadding(dp(22),dp(8),dp(22),dp(12)); return body;
    }
    private void details(JSONObject mod) {
        LinearLayout body=dialogBody();
        body.addView(text(mod.optString("description","Local ZIP package. Review the archive’s documentation and choose its intended game folder."),15,WHITE));
        String pkg=mod.optString("gamePackage"); Game target=game(pkg);
        if(target!=null)body.addView(AppIcons.row(this,target.title,target.pkg,17,WHITE));
        else body.addView(text("App: "+(pkg.isEmpty()?"Not assigned":pkg),13,LIME));
        body.addView(text("Version: "+mod.optString("version","local"),13,LIME));
        body.addView(text(mod.optString("instructions","Choose the directory the game or launcher documents for file-based mods. The ZIP’s paths are copied relative to that directory, unchanged. Statix cannot infer where an arbitrary game expects its mods."),14,WHITE));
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
                "Deletes only this downloaded package and listing from Statix. It does not change any game files.",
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
        ArrayList<String> names=new ArrayList<>(),packages=new ArrayList<>();
        for(Game g:games){names.add(g.title);packages.add(g.pkg);}
        new AlertDialog.Builder(this).setTitle("Choose app").setAdapter(AppIcons.adapter(this,names,packages,WHITE),(d,which)->{
            String pkg=games.get(which).pkg;
            work("Saving app",()->{mod.put("gamePackage",pkg);store.save();return "App selected";});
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
                "Close the game, then select its documented writable mods folder. ZIP paths are copied relative to that folder. Choosing the wrong folder will not activate the mod.\n\nAndroid/data and Android/obb are protected on recent Android versions. Statix does not bypass this restriction.",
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
        if(request==AppUninstaller.REQUEST_CODE){
            if(appUninstaller!=null)appUninstaller.returned(result);
            if(store!=null)refreshGameLibrary();
            return;
        }
        if(result!=RESULT_OK||data==null||data.getData()==null) return;
        Uri uri=data.getData();
        if(request==PICK_ROM_ART){
            String selectedRom=pendingRomArtwork;
            if(!selectedRom.isEmpty())work("Saving cover",()->{RomArtwork.importCover(this,selectedRom,uri);setTab("ROMs");return "";});
            return;
        }
        if(request==PICK_ROM_FOLDER) {
            if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0) {
                message("Read access not granted","Choose a folder Android allows Statix to read.");return;
            }
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            catch(SecurityException e){message("Folder permission unavailable","Android did not grant persistent read access. Choose the folder again.");return;}
            work("Scanning ROM folder",()->{
                JSONObject scan=new RomScanner(getContentResolver()).scan(uri,this::updateProgress);
                store.putRomRoot(scan);tab="ROMs";
                return "";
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
                tab="Library";return "ZIP imported";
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
                tab="Library";return "Mod files installed";
            });
        }
    }
    private void addSource() {
        EditText url=new EditText(this);url.setHint("https://your-source.example/catalog.json");
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        url.setSingleLine(true);
        LinearLayout body=dialogBody();
        body.addView(text("Add a trusted public Statix-compatible JSON catalog (formatVersion 1). No accounts or keys are needed. Generic Nexus, GitHub, or mod-page URLs are not catalog feeds.",14,WHITE));body.addView(url);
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
            return incoming.size()+" mods loaded";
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
                return "ZIP downloaded";
            } catch(Exception e){file.delete();mod.remove("archive");throw e;}
        });
    }
    void updateProgress(String value) {
        runOnUiThread(()->{if(progressLabel!=null&&!isFinishing()&&!isDestroyed())progressLabel.setText(value);});
    }
    void work(String title,Task task) {
        work(title,task,null);
    }
    void work(String title,Task task,Runnable afterSuccess) {
        if(busy) return;
        // Dismiss details/dialogs before showing a blocking operation.
        if(detailDialog!=null) {detailDialog.dismiss();detailDialog=null;}
        busy=true;
        progressLabel=text("Working…",15,WHITE);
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
                render();
                if(!success)message("Could not complete",finalResult);
                else {
                    if(finalResult!=null&&!finalResult.isEmpty())Toast.makeText(this,finalResult,Toast.LENGTH_SHORT).show();
                    if(afterSuccess!=null)afterSuccess.run();
                }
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
