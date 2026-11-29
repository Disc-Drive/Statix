package app.modport;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.util.*;

/** Native game-port library presented as Statix. */
final class RecompScreen {
    private android.os.Bundle pendingShelfSession;
    private boolean reopenSearch;
    android.os.Bundle saveSession(){
        android.os.Bundle state=new android.os.Bundle();
        state.putString("query",query);state.putString("platform",platform);state.putString("type",type);
        state.putString("compatibility",compatibility);state.putString("status",status);state.putString("selectedGame",selectedGame);
        state.putBoolean("searchOpen",searchControls!=null&&searchControls.getVisibility()==View.VISIBLE);
        if(shelf!=null)state.putBundle("shelf",shelf.saveSession());
        return state;
    }
    void restoreSession(android.os.Bundle state){
        if(state==null)return;
        query=state.getString("query","");platform=state.getString("platform","All platforms");
        type=state.getString("type","All types");compatibility=state.getString("compatibility","All builds");
        status=state.getString("status","All");selectedGame=state.getString("selectedGame","");
        reopenSearch=state.getBoolean("searchOpen",!query.isEmpty());pendingShelfSession=state.getBundle("shelf");
    }
    private static final String PREFS="recomp_browser";
    private final MainActivity ui;
    private final ModStore store;
    private final RecompDownloads downloads;
    private LinearLayout results,statusRow,platformRow,searchControls,downloadList;
    private FrameLayout resultsHost;
    private ImageView backdrop;
    private TextView filterButton;
    private RecompChrome chrome;
    private EditText searchField;
    private String query="",platform="All platforms",type="All types",compatibility="All builds",
            sort="Recently updated",status="All",selectedGame="";
    private HorizontalGameShelf shelf;
    private TextView inventoryLabel;
    private Set<String> favorites=new HashSet<>(),installedPackages=new HashSet<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable artworkChanged=this::refreshArtworkVisibility;
    private void refreshArtworkVisibility(){
        if(resultsHost==null||!resultsHost.isAttachedToWindow()||store.showUnavailableArtwork())return;
        if(shelf!=null){
            List<RecompLibrary.Game> games=selectGames();
            if(games.isEmpty())fill(false);
            else{shelf.replace(shelfItems(games));updateInventory(games.size());}
        }else fill(false);
        drawStatusChips(screenWidthDp()>=760);
    }
    private final Runnable poll=new Runnable(){public void run(){if(!ui.isWorking())fillDownloads();handler.postDelayed(this,2000);}};

    RecompScreen(MainActivity ui,ModStore store) {
        this.ui=ui;this.store=store;downloads=new RecompDownloads(ui,store);restorePreferences();refreshInstalledPackages();
    }
    static void refresh(MainActivity ui,ModStore store) {
        ui.work("Refreshing catalogs",()->{
            CatalogSources.Update update=CatalogSources.fetch(store);CatalogSources.apply(store,update);
            ui.setTab("Recomps");return update.warning;
        });
    }
    void refreshInstalledPackages() {
        installedPackages=new HashSet<>(ui.installedPackages());
        if(shelf!=null){List<RecompLibrary.Game> games=selectGames();shelf.replace(shelfItems(games));updateInventory(games.size());}
    }

    void render(LinearLayout parent) {
        restorePreferences();
        int width=screenWidthDp();boolean landscape=width>=760;
        LinearLayout shell=ui.column();shell.setPadding(ui.dpSize(18),ui.dpSize(7),ui.dpSize(18),ui.dpSize(9));
        parent.addView(shell,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout controls=ui.column();controls.setTag("recompCollapsibleHeader");shell.addView(controls);
        LinearLayout header=ui.row();header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand=AppIcons.row(ui,"STATIX",ui.getPackageName(),18,MainActivity.WHITE);
        ((TextView)brand.getChildAt(1)).setTextColor(ui.isLightAppearance()?MainActivity.INK:MainActivity.ORANGE);
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        Button searchButton=ui.button("Search",false,this::openSearch);
        searchButton.setGravity(Gravity.CENTER);searchButton.setIncludeFontPadding(false);
        searchButton.setPadding(ui.dpSize(12),0,ui.dpSize(12),0);
        searchButton.setCompoundDrawablePadding(ui.dpSize(6));
        searchButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
                new ToolbarIconDrawable(ToolbarIconDrawable.Kind.SEARCH,MainActivity.INK,ui.dpSize(18)),null,null,null);
        searchButton.setContentDescription("Search");
        header.addView(searchButton,new LinearLayout.LayoutParams(ui.dpSize(114),ui.dpSize(42)));
        iconButton(header,ToolbarIconDrawable.Kind.REFRESH,"Refresh catalog",()->refresh(ui,store));
        iconButton(header,ToolbarIconDrawable.Kind.SORT,"Sort and filters",this::showFilters);
        iconButton(header,ToolbarIconDrawable.Kind.MORE,"Tools",this::showTools);
        controls.addView(header);
        HorizontalScrollView statusScroll=new HorizontalScrollView(ui);
        statusScroll.setHorizontalScrollBarEnabled(false);statusScroll.setFillViewport(true);
        statusScroll.setPadding(ui.dpSize(8),ui.dpSize(7),0,ui.dpSize(7));
        statusScroll.setBackground(ui.rounded(ui.isLightAppearance()?MainActivity.SURFACE:Color.argb(150,9,15,22),14));
        statusRow=ui.row();statusRow.setTag("recompStatusTabs");statusRow.setGravity(Gravity.CENTER);
        statusScroll.addView(statusRow);
        LinearLayout.LayoutParams statusParams=new LinearLayout.LayoutParams(-1,-2);
        statusParams.setMargins(0,ui.dpSize(9),0,0);controls.addView(statusScroll,statusParams);
        drawStatusChips(landscape);

        platformRow=ui.row();platformRow.setGravity(Gravity.CENTER);
        platformRow.setPadding(0,ui.dpSize(5),0,ui.dpSize(5));
        FrameLayout platformBar=new FrameLayout(ui);
        platformBar.addView(platformRow,new FrameLayout.LayoutParams(-1,-2));
        ImageButton chromeToggle=icon(ToolbarIconDrawable.Kind.UP,MainActivity.MUTED);
        chromeToggle.setTag("recompChromeToggle");chromeToggle.setContentDescription("Hide navigation and filters");
        chromeToggle.setFocusable(true);chromeToggle.setClickable(true);chromeToggle.setBackground(null);
        FrameLayout.LayoutParams toggleParams=new FrameLayout.LayoutParams(ui.dpSize(44),ui.dpSize(48),Gravity.END|Gravity.CENTER_VERTICAL);
        platformBar.addView(chromeToggle,toggleParams);shell.addView(platformBar);
        chrome=new RecompChrome(controls,ui.findViewById(android.R.id.content).findViewWithTag("mainNavigationBar"),
                ui.dpSize(40),ui.dpSize(20),()->searchField==null||!searchField.hasFocus(),compact->{
            chromeToggle.setSelected(compact);chromeToggle.setImageDrawable(new ToolbarIconDrawable(
                    compact?ToolbarIconDrawable.Kind.DOWN:ToolbarIconDrawable.Kind.UP,MainActivity.MUTED,ui.dpSize(22)));
            chromeToggle.setContentDescription(compact?"Show navigation and filters":"Hide navigation and filters");
        });
        chromeToggle.setOnClickListener(v->chrome.toggle());
        chromeToggle.setOnFocusChangeListener((v,focused)->chromeToggle.setBackground(
                focused?ui.rounded(MainActivity.SURFACE,12):null));
        drawPlatformChips();

        searchControls=ui.row();searchControls.setGravity(Gravity.CENTER_VERTICAL);
        searchField=new EditText(ui);searchField.setSingleLine(true);searchField.setHint("Search ports and projects");
        searchField.setTextColor(MainActivity.INK);searchField.setHintTextColor(MainActivity.MUTED);
        searchField.setTextSize(14);searchField.setPadding(ui.dpSize(12),ui.dpSize(5),ui.dpSize(12),ui.dpSize(5));
        searchField.setBackground(ui.rounded(MainActivity.SURFACE,18));searchField.setText(query);
        searchField.setContentDescription("Search games, platforms or projects");
        searchControls.addView(searchField,new LinearLayout.LayoutParams(0,ui.dpSize(40),1));
        filterButton=ui.text("Filter · "+filterLabel()+"  ▾",12,MainActivity.INK);
        filterButton.setGravity(Gravity.CENTER);filterButton.setFocusable(true);filterButton.setClickable(true);
        filterButton.setPadding(ui.dpSize(10),0,ui.dpSize(10),0);filterButton.setBackground(ui.rounded(MainActivity.SURFACE,18));
        filterButton.setOnClickListener(v->showFilters());
        searchControls.addView(filterButton,new LinearLayout.LayoutParams(-2,ui.dpSize(38)));
        TextView reset=ui.text("Reset",12,MainActivity.ORANGE);reset.setGravity(Gravity.CENTER);
        reset.setFocusable(true);reset.setClickable(true);reset.setPadding(ui.dpSize(9),0,ui.dpSize(3),0);
        reset.setOnClickListener(v->reset());searchControls.addView(reset);
        TextView closeSearch=ui.text("×",17,MainActivity.MUTED);closeSearch.setGravity(Gravity.CENTER);
        closeSearch.setContentDescription("Hide search controls");closeSearch.setFocusable(true);closeSearch.setClickable(true);
        closeSearch.setPadding(ui.dpSize(8),0,0,0);
        closeSearch.setOnClickListener(v->{
            if(query.isEmpty()) {
                searchControls.setVisibility(View.GONE);
                InputMethodManager input=(InputMethodManager)ui.getSystemService(Context.INPUT_METHOD_SERVICE);
                input.hideSoftInputFromWindow(searchField.getWindowToken(),0);
            }
        });
        searchControls.addView(closeSearch,new LinearLayout.LayoutParams(ui.dpSize(28),ui.dpSize(38)));
        shell.addView(searchControls);
        boolean expanded=!query.isEmpty()||reopenSearch;
        searchControls.setVisibility(expanded?View.VISIBLE:View.GONE);
        searchField.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                query=s.toString();
                if(!query.isEmpty())searchControls.setVisibility(View.VISIBLE);
                fill();
            }
            public void afterTextChanged(Editable s){}
        });

        resultsHost=new FrameLayout(ui);resultsHost.setTag("recompViewport");resultsHost.setBackgroundColor(MainActivity.PAPER);
        Artwork.observe(resultsHost,()->{
            handler.removeCallbacks(artworkChanged);handler.postDelayed(artworkChanged,200);
        });
        backdrop=new ImageView(ui);backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.setAlpha(.22f);resultsHost.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(ui);shade.setTag("libraryTint");
        shade.setBackgroundColor(ui.isLightAppearance()?Color.argb(230,231,234,229):0x9b0f151c);
        resultsHost.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        results=ui.column();resultsHost.addView(results,new FrameLayout.LayoutParams(-1,-1));
        shell.addView(resultsHost,new LinearLayout.LayoutParams(-1,0,1));
        fill();
        HorizontalGameShelf entryShelf=shelf;
        if(entryShelf!=null)entryShelf.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            public void onLayoutChange(View view,int l,int t,int r,int b,int oldL,int oldT,int oldR,int oldB){
                if(b<=t)return;view.removeOnLayoutChangeListener(this);
                view.post(()->{
                    if(shelf==entryShelf&&!searchField.hasFocus()&&!ui.isWorking())entryShelf.focusIndex(entryShelf.selectedIndex());
                });
            }
        });
    }

    private int screenWidthDp(){return (int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);}
    private ImageButton icon(ToolbarIconDrawable.Kind kind,int color){
        ImageButton button=new ImageButton(ui);button.setPadding(ui.dpSize(8),ui.dpSize(8),ui.dpSize(8),ui.dpSize(8));
        button.setScaleType(ImageView.ScaleType.CENTER);button.setImageTintList(null);
        button.setImageDrawable(new ToolbarIconDrawable(kind,color,ui.dpSize(22)));return button;
    }
    private void iconButton(LinearLayout row,ToolbarIconDrawable.Kind kind,String label,Runnable action) {
        ImageButton button=icon(kind,MainActivity.INK);
        button.setContentDescription(label);button.setFocusable(true);button.setClickable(true);
        button.setBackground(ui.rounded(MainActivity.SURFACE,22));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ui.dpSize(40),ui.dpSize(40));
        lp.setMargins(ui.dpSize(4),0,0,0);row.addView(button,lp);
        button.setOnClickListener(v->action.run());
        button.setOnFocusChangeListener((v,focused)->{
            GradientDrawable bg=ui.rounded(MainActivity.SURFACE,22);
            if(focused)bg.setStroke(ui.dpSize(2),MainActivity.ORANGE);button.setBackground(bg);
        });
    }
    private void openSearch() {
        if(searchControls==null)return;
        chrome.show();
        searchControls.setVisibility(View.VISIBLE);
        searchField.requestFocus();
        searchField.post(()->((InputMethodManager)ui.getSystemService(Context.INPUT_METHOD_SERVICE))
                .showSoftInput(searchField,InputMethodManager.SHOW_IMPLICIT));
    }
    private void chip(LinearLayout row,String label,boolean active,Runnable action) {
        TextView b=ui.heading(label,13,active?Color.rgb(31,35,41):MainActivity.INK);
        b.setGravity(Gravity.CENTER);b.setSingleLine(true);b.setPadding(ui.dpSize(15),0,ui.dpSize(15),0);
        b.setBackground(ui.rounded(active?MainActivity.WHITE:MainActivity.SURFACE,22));
        b.setFocusable(true);b.setClickable(true);b.setContentDescription(label);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,ui.dpSize(38));lp.setMargins(0,0,ui.dpSize(8),0);row.addView(b,lp);
        b.setOnClickListener(v->action.run());
        b.setOnFocusChangeListener((v,focus)->{
            GradientDrawable bg=ui.rounded(active?MainActivity.WHITE:MainActivity.SURFACE,22);
            if(focus)bg.setStroke(ui.dpSize(2),MainActivity.ORANGE);b.setBackground(bg);
        });
    }
    private void drawStatusChips(boolean landscape) {
        if(statusRow==null)return;statusRow.removeAllViews();
        for(String value:RecompLibrary.STATUSES) {
            chip(statusRow,value+"  "+countFor(value),value.equals(status),()->{
                status=value;drawStatusChips(landscape);fill();
            });
        }
    }
    private void drawPlatformChips() {
        if(platformRow==null)return;platformRow.removeAllViews();
        String label="All platforms".equals(platform)?"All":platform;
        Button subtitle=ui.button("Platform: "+label+"  ▾",false,this::showPlatforms);subtitle.setTextSize(18);
        subtitle.setTag("recompPlatformSelector");subtitle.setContentDescription("Select platform: "+label);
        subtitle.setGravity(Gravity.CENTER);subtitle.setMinHeight(ui.dpSize(48));
        subtitle.setSingleLine(true);subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subtitle.setMaxWidth(ui.dpSize(Math.max(120,screenWidthDp()-140)));
        subtitle.setPadding(ui.dpSize(18),0,ui.dpSize(18),0);
        subtitle.setFocusable(true);subtitle.setClickable(true);
        subtitle.setMinWidth(ui.dpSize(196));
        GradientDrawable plate=ui.rounded(MainActivity.SURFACE,11);plate.setStroke(ui.dpSize(1),MainActivity.LINE);subtitle.setBackground(plate);
        subtitle.setOnFocusChangeListener((v,focused)->{
            GradientDrawable bg=ui.rounded(MainActivity.SURFACE,11);
            bg.setStroke(ui.dpSize(focused?2:1),focused?MainActivity.ORANGE:MainActivity.LINE);subtitle.setBackground(bg);
            if(focused&&chrome!=null)chrome.showFromFocus();
        });
        platformRow.addView(subtitle,new LinearLayout.LayoutParams(-2,-2));
    }
    private void showPlatforms(){
        chrome.show();
        List<String> values=new ArrayList<>();values.add("All");values.addAll(platformCounts().keySet());
        chooseValue("Platform",values,"All platforms".equals(platform)?"All":platform,value->{
            platform="All".equals(value)?"All platforms":value;
            drawPlatformChips();drawStatusChips(screenWidthDp()>=760);fill();
        });
    }

    private List<RecompLibrary.Game> selectGames() {
        RecompLibrary.Options options=new RecompLibrary.Options();
        options.query=query;options.platform=platform;options.type=type;
        options.compatibility=compatibility;options.sort=sort;options.status=status;
        return visibleArtwork(RecompLibrary.select(store.recomps(),options,favorites,installedPackages,
                System.currentTimeMillis(),Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS));
    }
    private List<RecompLibrary.Game> visibleArtwork(List<RecompLibrary.Game> games){
        if(!store.showUnavailableArtwork())games.removeIf(game->!Artwork.available(ui,game.entry));
        return games;
    }
    private void fill() {
        fill(true);
    }
    private void fill(boolean revealControls) {
        if(results==null)return;if(revealControls)chrome.show();results.removeAllViews();shelf=null;inventoryLabel=null;
        List<RecompLibrary.Game> games=selectGames();
        if(games.isEmpty()) {
            if(backdrop!=null)backdrop.setImageDrawable(null);
            boolean hidden=!store.showUnavailableArtwork()&&store.recomps().length()>0;
            ui.note(results,store.recomps().length()==0?"No ports in the library":hidden?"No matching recomps with artwork":"No matching games",
                    store.recomps().length()==0?"Refresh the catalog to browse available Android builds.":
                            hidden?"Change your filters or reveal missing artwork in Settings.":"Try another status, platform or search.");
            return;
        }
        RecompLibrary.Game selected=pendingShelfSession==null?null:findSelected(games);if(selected==null)selected=games.get(0);
        selectedGame=selected.id;setBackdrop(selected);
        renderShelf(games,selected);
    }
    private List<HorizontalGameShelf.Item> shelfItems(List<RecompLibrary.Game> games){
        List<HorizontalGameShelf.Item> items=new ArrayList<>();
        for(RecompLibrary.Game game:games)items.add(new HorizontalGameShelf.Item(game.id,game.name,game.entry.optString("package"),
                game.entry.optString("platform"),game.entry,RecompLibrary.installed(game,installedPackages)));
        return items;
    }
    private void renderShelf(List<RecompLibrary.Game> games,RecompLibrary.Game selected){
        TextView title=ui.heading(selected.name,20,MainActivity.INK);title.setGravity(Gravity.CENTER);
        title.setTag("recompSelectedTitle");title.setMinLines(screenWidthDp()>=760?1:2);title.setEllipsize(null);
        title.setPadding(ui.dpSize(12),ui.dpSize(3),ui.dpSize(12),ui.dpSize(3));
        title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        results.addView(title,new LinearLayout.LayoutParams(-1,-2));
        shelf=new HorizontalGameShelf(ui,true,shelfItems(games),item->{
            selectedGame=item.id;title.setText(item.name);
            for(RecompLibrary.Game game:games)if(game.id.equals(item.id)){setBackdrop(game);break;}
        },item->{
            selectedGame=item.id;
            for(RecompLibrary.Game game:games)if(game.id.equals(item.id)){details(game);break;}
        });
        shelf.setTag("recompShelf");results.addView(shelf,new LinearLayout.LayoutParams(-1,0,1));
        shelf.restoreSession(pendingShelfSession);pendingShelfSession=null;
        inventoryLabel=ui.text("",11,MainActivity.MUTED);inventoryLabel.setTag("recompInventory");
        results.addView(inventoryLabel);updateInventory(games.size());
    }
    private void updateInventory(int matches){
        if(inventoryLabel==null)return;
        inventoryLabel.setText(matches+" matching games · "+gameCount()+" in catalog");
    }
    private RecompLibrary.Game findSelected(List<RecompLibrary.Game> games) {
        for(RecompLibrary.Game game:games)if(game.id.equals(selectedGame))return game;
        return null;
    }
    private void setBackdrop(RecompLibrary.Game game) {
        if(backdrop==null)return;
        String source=Artwork.source(game.entry,"hero");
        if(source.isEmpty()){backdrop.setImageDrawable(null);return;}
        Artwork.bind(backdrop,game.entry,"hero");backdrop.setAlpha(.22f);
    }
    private void tag(LinearLayout parent,String text) {
        if(text==null||text.trim().isEmpty())return;
        TextView t=ui.text(text,10,MainActivity.INK);t.setPadding(ui.dpSize(9),ui.dpSize(3),ui.dpSize(9),ui.dpSize(3));
        t.setBackground(ui.rounded(MainActivity.LINE,16));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.setMargins(0,0,ui.dpSize(6),0);parent.addView(t,lp);
    }
    private void details(RecompLibrary.Game game) {
        refreshInstalledPackages();
        new RecompDetails(ui,downloads,game,new RecompDetails.FavoriteState(){
            public boolean isFavorite(){return favorites.contains(game.id);}
            public void toggle(){toggleFavorite(game.id);}
        },new HashSet<>(installedPackages),sort).show();
    }
    private void toggleFavorite(String id) {
        favorites=new HashSet<>(favorites);
        if(!favorites.add(id))favorites.remove(id);
        ui.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putStringSet("favorites",new HashSet<>(favorites)).apply();
        drawStatusChips(screenWidthDp()>=760);fill();
    }

    private void showFilters() {
        String[] choices={"Build type · "+type,"Device requirements · "+compatibility,"Sort · "+sort,"Reset filters"};
        new AlertDialog.Builder(ui).setTitle("Search & filters").setItems(choices,(d,w)->{
            if(w==0)chooseValue("Build type",availableTypes(),type,value->{type=value;updateFilterLabel();drawStatusChips(screenWidthDp()>=760);fill();});
            else if(w==1)chooseValue("Device requirements",Arrays.asList(RecompBrowse.COMPATIBILITY),compatibility,value->{compatibility=value;updateFilterLabel();drawStatusChips(screenWidthDp()>=760);fill();});
            else if(w==2)chooseValue("Sort games",Arrays.asList(RecompBrowse.SORTS),sort,value->{
                if(!ui.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString("sort",value).commit()){
                    ui.showError("Could not save the sort order.");return;
                }
                sort=value;updateFilterLabel();drawStatusChips(screenWidthDp()>=760);fill();
            });
            else reset();
        }).setNegativeButton("Close",null).show();
    }
    private interface ValueSelected{void set(String value);}
    private void chooseValue(String title,List<String> values,String selected,ValueSelected callback) {
        String[] labels=values.toArray(new String[0]);
        new AlertDialog.Builder(ui).setTitle(title).setSingleChoiceItems(labels,values.indexOf(selected),(dialog,which)->{
            callback.set(labels[which]);dialog.dismiss();
        }).setNegativeButton("Cancel",null).show();
    }
    private List<String> availableTypes() {
        TreeSet<String> values=new TreeSet<>();values.add("All types");JSONArray entries=store.recomps();
        for(int i=0;i<entries.length();i++){JSONObject e=entries.optJSONObject(i);if(e!=null&&!e.optString("type").isEmpty())values.add(e.optString("type"));}
        return new ArrayList<>(values);
    }
    private void updateFilterLabel(){if(filterButton!=null)filterButton.setText("Filter · "+filterLabel()+"  ▾");}
    private void showTools() {
        String[] tools={"Reset filters","Retry artwork"};
        new AlertDialog.Builder(ui).setTitle("Catalog options").setItems(tools,(d,w)->{
            if(w==0){reset();fill();}
            else{Artwork.resetFailures(ui);fill();}
        }).show();
    }
    private void reset() {
        query="";platform="All platforms";type="All types";compatibility="All builds";
        status="All";reopenSearch=false;
        if(searchField!=null){searchField.setText("");searchControls.setVisibility(View.GONE);}
        updateFilterLabel();drawStatusChips(screenWidthDp()>=760);drawPlatformChips();fill();
    }
    private int countFor(String wanted) {
        RecompLibrary.Options options=new RecompLibrary.Options();options.query=query;options.platform=platform;
        options.type=type;options.compatibility=compatibility;options.sort=sort;options.status=wanted;
        return visibleArtwork(RecompLibrary.select(store.recomps(),options,favorites,installedPackages,System.currentTimeMillis(),
                Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS)).size();
    }
    private TreeMap<String,Integer> platformCounts() {
        TreeMap<String,Integer> counts=new TreeMap<>();HashMap<String,Set<String>> seen=new HashMap<>();
        JSONArray entries=store.recomps();
        for(int i=0;i<entries.length();i++) {
            JSONObject e=entries.optJSONObject(i);if(e==null)continue;String p=e.optString("platform","");
            if(!store.showUnavailableArtwork()&&!Artwork.available(ui,e))continue;
            if(p.isEmpty())continue;Set<String> ids=seen.get(p);
            if(ids==null){ids=new HashSet<>();seen.put(p,ids);}
            if(ids.add(RecompLibrary.key(e)))counts.put(p,ids.size());
        }
        return counts;
    }
    private int gameCount() {
        HashSet<String> ids=new HashSet<>();JSONArray entries=store.recomps();
        for(int i=0;i<entries.length();i++){JSONObject e=entries.optJSONObject(i);if(e!=null)ids.add(RecompLibrary.key(e));}
        return ids.size();
    }
    private String filterLabel() {
        if(!"All types".equals(type))return type;
        if(!"All builds".equals(compatibility))return compatibility;
        if(!"Recently updated".equals(sort))return sort;return "Filters";
    }
    private void restorePreferences() {
        SharedPreferences p=ui.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        // Sort and favorites are durable preferences; filters belong only to the active Android task.
        sort=p.getString("sort","Recently updated");
        if(!Arrays.asList(RecompBrowse.SORTS).contains(sort))sort="Recently updated";
        p.edit().remove("query").remove("platform").remove("type").remove("compatibility")
                .remove("status").remove("selectedGame").apply();
        favorites=new HashSet<>(p.getStringSet("favorites",Collections.emptySet()));
        JSONObject aliases=store.state.optJSONObject("recompAliases");
        if(aliases!=null){
            Set<String> canonical=new HashSet<>();for(String id:favorites)canonical.add(aliases.optString(id,id));
            if(!canonical.equals(favorites)){favorites=canonical;p.edit().putStringSet("favorites",favorites).apply();}
            selectedGame=aliases.optString(selectedGame,selectedGame);
        }
    }
    private Button smallButton(String title,Runnable action) {
        Button b=ui.button(title,false,action);b.setTextSize(12);b.setMinHeight(ui.dpSize(36));return b;
    }
    private void openProject(String repo) {
        if(repo==null||repo.trim().isEmpty()){ui.showError("Project link is not available.");return;}
        try {
            String url=repo.startsWith("http://")||repo.startsWith("https://")?repo:"https://github.com/"+repo;
            ui.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));
        }catch(ActivityNotFoundException e){ui.showError("No browser installed");}
    }
    void renderDownloads(LinearLayout parent) {
        parent.addView(ui.heading("Downloads",28,MainActivity.INK));
        parent.addView(ui.text("Recomp Android releases · download status updates automatically",13,MainActivity.MUTED));
        downloadList=ui.column();parent.addView(downloadList);fillDownloads();watchDownloads(parent);
    }
    private void watchDownloads(LinearLayout parent) {
        parent.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){handler.removeCallbacks(poll);handler.postDelayed(poll,2000);}
            public void onViewDetachedFromWindow(View v){handler.removeCallbacks(poll);}
        });
        if(parent.isAttachedToWindow())handler.postDelayed(poll,2000);
    }
    private void fillDownloads() {
        if(downloadList==null)return;downloadList.removeAllViews();
        if(store.recompDownloads().length()==0) {
            if("Downloads".equals(ui.currentTab()))ui.note(downloadList,"Nothing downloaded yet","Browse the library and choose an Android build to add it here.");
            return;
        }
        if(!"Downloads".equals(ui.currentTab()))downloadList.addView(ui.heading("Downloads",22,MainActivity.INK));
        for(int i=store.recompDownloads().length()-1;i>=0;i--) {
            JSONObject record=store.recompDownloads().optJSONObject(i);if(record==null)continue;
            RecompDownloads.Status state=downloads.status(record);
            boolean installed=downloads.isInstalled(record),update=installed&&downloads.hasDownloadedUpdate(record);
            LinearLayout card=ui.card(downloadList);
            card.setTag("download:"+record.optLong("downloadId"));
            card.addView(AppIcons.row(ui,record.optString("name"),record.optString("package"),17,MainActivity.INK));
            card.addView(ui.text(record.optString("version")+" · "+(installed&&!update?"Installed":update?"Update downloaded":state.label)+
                    (state.total>0?" · "+size(state.downloaded)+" / "+size(state.total):""),13,MainActivity.MUTED));
            String installState=record.optString("autoInstall",""),message="";
            if("awaitingPermission".equals(installState))message="Waiting for installer permission";
            else if("permissionNeeded".equals(installState))message="Allow Statix to install this package";
            else if("opened".equals(installState))message="Installer opened";
            else if("pending".equals(installState)&&state.code==DownloadManager.STATUS_SUCCESSFUL)message="Preparing installer";
            else if("failed".equals(installState))message=record.optString("installError","Install could not be prepared");
            if(!installed&&!message.isEmpty())card.addView(ui.text(message,12,"failed".equals(installState)?MainActivity.ORANGE:MainActivity.MUTED));
            if(installed)card.addView(ui.button("Open",true,()->ui.openInstalledGame(record.optString("package"))));
            if(installed)card.addView(ui.button("Uninstall app",false,()->ui.uninstallApp(record.optString("package"))));
            if(state.code==DownloadManager.STATUS_SUCCESSFUL&&(!installed||update))
                card.addView(ui.button(update?"Update":"failed".equals(installState)?"Retry install":"Install",true,()->ui.installRecomp(record)));
            card.addView(ui.button(state.code==DownloadManager.STATUS_RUNNING||state.code==DownloadManager.STATUS_PENDING?"Cancel download":"Remove APK",false,()->
                    new AlertDialog.Builder(ui).setTitle("Remove download?").setMessage("Deletes the downloaded APK, not the installed app.")
                            .setNegativeButton("Keep",null).setPositiveButton("Remove",(d,w)->ui.work("Removing download",()->{downloads.remove(record);return "";})).show()));
        }
    }
    private static String size(long bytes){return bytes<0?"Size unknown":String.format(Locale.ROOT,"%.1f MiB",bytes/(1024.0*1024.0));}
}
