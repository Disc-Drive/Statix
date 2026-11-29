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
    private int limit=48;
    private Set<String> favorites=new HashSet<>(),installedPackages=new HashSet<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable artworkChanged=this::refreshArtworkVisibility;
    private void refreshArtworkVisibility(){
        if(resultsHost==null||!resultsHost.isAttachedToWindow()||store.showUnavailableArtwork())return;
        View old=resultsHost.findViewWithTag("recompGridScroll");int y=old==null?0:old.getScrollY();
        fill(false);drawStatusChips(screenWidthDp()>=760);
        View replacement=resultsHost.findViewWithTag("recompGridScroll");
        if(replacement!=null)replacement.post(()->replacement.scrollTo(0,y));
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
        Button searchButton=ui.button("⌕  Search",false,this::openSearch);
        searchButton.setContentDescription("Search");
        header.addView(searchButton,new LinearLayout.LayoutParams(ui.dpSize(114),ui.dpSize(42)));
        iconButton(header,"↻","Refresh catalog",()->refresh(ui,store));
        iconButton(header,"⇅","Sort and filters",this::showFilters);
        iconButton(header,"⋯","Tools",this::showTools);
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
        TextView chromeToggle=ui.heading("⌃",22,MainActivity.MUTED);
        chromeToggle.setTag("recompChromeToggle");chromeToggle.setContentDescription("Hide navigation and filters");
        chromeToggle.setGravity(Gravity.CENTER);chromeToggle.setFocusable(true);chromeToggle.setClickable(true);
        FrameLayout.LayoutParams toggleParams=new FrameLayout.LayoutParams(ui.dpSize(44),ui.dpSize(48),Gravity.END|Gravity.CENTER_VERTICAL);
        platformBar.addView(chromeToggle,toggleParams);shell.addView(platformBar);
        chrome=new RecompChrome(controls,ui.findViewById(android.R.id.content).findViewWithTag("mainNavigationBar"),
                ui.dpSize(40),ui.dpSize(20),()->searchField==null||!searchField.hasFocus(),compact->{
            chromeToggle.setSelected(compact);chromeToggle.setText(compact?"⌄":"⌃");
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
        boolean expanded=!query.isEmpty();
        searchControls.setVisibility(expanded?View.VISIBLE:View.GONE);
        searchField.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                query=s.toString();limit=48;persist("query",query);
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
    }

    private int screenWidthDp(){return (int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);}
    private void iconButton(LinearLayout row,String glyph,String label,Runnable action) {
        TextView button=ui.heading(glyph,25,MainActivity.INK);button.setGravity(Gravity.CENTER);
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
                status=value;persist("status",value);limit=48;drawStatusChips(landscape);fill();
            });
        }
    }
    private void drawPlatformChips() {
        if(platformRow==null)return;platformRow.removeAllViews();
        String label="All platforms".equals(platform)?"All":platform;
        TextView subtitle=ui.heading(label+"  ▾",22,MainActivity.INK);
        subtitle.setTag("recompPlatformSelector");subtitle.setContentDescription("Select platform: "+label);
        subtitle.setGravity(Gravity.CENTER);subtitle.setMinHeight(ui.dpSize(48));
        subtitle.setSingleLine(true);subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subtitle.setMaxWidth(ui.dpSize(Math.max(120,screenWidthDp()-140)));
        subtitle.setPadding(ui.dpSize(18),0,ui.dpSize(18),0);
        subtitle.setFocusable(true);subtitle.setClickable(true);
        subtitle.setOnClickListener(v->showPlatforms());
        subtitle.setOnFocusChangeListener((v,focused)->{
            subtitle.setBackground(focused?ui.rounded(MainActivity.SURFACE,12):null);
            if(focused&&chrome!=null)chrome.showFromFocus();
        });
        platformRow.addView(subtitle,new LinearLayout.LayoutParams(-2,-2));
    }
    private void showPlatforms(){
        chrome.show();
        List<String> values=new ArrayList<>();values.add("All");values.addAll(platformCounts().keySet());
        chooseValue("Platform",values,"All platforms".equals(platform)?"All":platform,value->{
            platform="All".equals(value)?"All platforms":value;limit=48;persist("platform",platform);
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
        if(results==null)return;if(revealControls)chrome.show();results.removeAllViews();
        List<RecompLibrary.Game> games=selectGames();
        if(games.isEmpty()) {
            if(backdrop!=null)backdrop.setImageDrawable(null);
            boolean hidden=!store.showUnavailableArtwork()&&store.recomps().length()>0;
            ui.note(results,store.recomps().length()==0?"No ports in the library":hidden?"No matching recomps with artwork":"No matching games",
                    store.recomps().length()==0?"Refresh the catalog to browse available Android builds.":
                            hidden?"Change your filters or reveal missing artwork in Settings.":"Try another status, platform or search.");
            return;
        }
        RecompLibrary.Game selected=findSelected(games);if(selected==null)selected=games.get(0);
        selectedGame=selected.id;persist("selectedGame",selectedGame);setBackdrop(selected);
        int width=screenWidthDp();
        if(width>=760)renderLandscape(games,width,selected);
        else renderPortrait(games,width);
    }
    private RecompLibrary.Game findSelected(List<RecompLibrary.Game> games) {
        for(RecompLibrary.Game game:games)if(game.id.equals(selectedGame))return game;
        return null;
    }
    private void renderLandscape(List<RecompLibrary.Game> games,int width,RecompLibrary.Game selected) {
        LinearLayout row=ui.row();row.setGravity(Gravity.TOP);
        LinearLayout preview=ui.column();preview.setPadding(ui.dpSize(12),ui.dpSize(12),ui.dpSize(12),ui.dpSize(13));
        preview.setBackground(ui.rounded(ui.isLightAppearance()?MainActivity.SURFACE:Color.argb(220,10,14,23),18));
        int previewWidth=Math.max(260,Math.min(360,width/3));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(ui.dpSize(previewWidth),-2);
        pp.setMargins(0,ui.dpSize(3),ui.dpSize(16),0);row.addView(preview,pp);
        renderPreview(preview,selected);

        ScrollView gridScroll=new ScrollView(ui);gridScroll.setFillViewport(false);
        chrome.follow(gridScroll);
        gridScroll.setVerticalScrollBarEnabled(false);
        LinearLayout gridContent=ui.column();gridContent.setPadding(0,ui.dpSize(2),0,ui.dpSize(10));
        gridScroll.addView(gridContent);
        row.addView(gridScroll,new LinearLayout.LayoutParams(0,-1,1));
        results.addView(row,new LinearLayout.LayoutParams(-1,-1));
        addGameGrid(gridContent,games,width>=1100?5:width>=900?4:3,width-previewWidth-48);
        addGridFooter(gridContent,games.size());
    }
    private void renderPortrait(List<RecompLibrary.Game> games,int width) {
        ScrollView scroll=new ScrollView(ui);scroll.setFillViewport(false);
        chrome.follow(scroll);
        LinearLayout content=ui.column();content.setPadding(0,ui.dpSize(3),0,ui.dpSize(12));
        scroll.addView(content);results.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        addGameGrid(content,games,width<600?2:width<700?3:4,width);addGridFooter(content,games.size());
    }
    private void addGameGrid(LinearLayout parent,List<RecompLibrary.Game> games,int columns,int width) {
        int tileWidth=Math.max(90,(width-((columns-1)*8))/columns);
        int coverHeight=Math.round(tileWidth*1.5f);
        int shown=Math.min(games.size(),limit);LinearLayout row=null;
        for(int i=0;i<shown;i++) {
            if(i%columns==0){row=ui.row();row.setGravity(Gravity.TOP);parent.addView(row);}
            RecompLibrary.Game game=games.get(i);
            LinearLayout tile=ui.column();tile.setPadding(ui.dpSize(3),ui.dpSize(4),ui.dpSize(3),ui.dpSize(4));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            lp.setMargins(0,ui.dpSize(3),ui.dpSize(8),ui.dpSize(6));row.addView(tile,lp);
            ImageView cover=new CoverView(ui);
            tile.addView(cover,new LinearLayout.LayoutParams(-1,ui.dpSize(coverHeight)));
            Artwork.bind(cover,game.entry,"cover");
            LinearLayout identity=AppIcons.row(ui,game.name,game.entry.optString("package"),14,MainActivity.INK);
            TextView name=(TextView)identity.getChildAt(1);name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(identity);
            TextView sub=ui.text(game.entry.optString("platform"),11,MainActivity.MUTED);
            sub.setSingleLine(true);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(sub);
            if(RecompLibrary.installed(game,installedPackages))tile.addView(ui.text("Installed",10,MainActivity.ORANGE));
            tile.setFocusable(true);tile.setClickable(true);
            String currentStatus=RecompBrowse.compatibility(game.entry,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
            tile.setContentDescription(game.name+", "+game.entry.optString("platform")+", "+currentStatus+", details and download");
            tile.setOnClickListener(v->{selectedGame=game.id;persist("selectedGame",selectedGame);details(game);});
            tile.setOnFocusChangeListener((v,focus)->{
                GradientDrawable bg=ui.rounded(focus?MainActivity.SURFACE:MainActivity.PAPER,12);
                if(focus)bg.setStroke(ui.dpSize(2),MainActivity.ORANGE);v.setBackground(bg);
                if(focus&&screenWidthDp()>=760) {
                    selectedGame=game.id;persist("selectedGame",selectedGame);
                    renderPreviewInResults(game);
                }
            });
        }
    }
    private void addGridFooter(LinearLayout parent,int total) {
        int shown=Math.min(total,limit);
        Set<String> catalogIds=new HashSet<>();for(int i=0;i<store.recomps().length();i++)catalogIds.add(RecompLibrary.key(store.recomps().optJSONObject(i)));
        TextView count=ui.text(shown+" shown · "+total+" match filters & artwork · "+catalogIds.size()+" in catalog",11,MainActivity.MUTED);
        count.setPadding(ui.dpSize(4),ui.dpSize(8),0,ui.dpSize(6));parent.addView(count);
        if(total>shown)parent.addView(smallButton("Show more",()->{limit+=48;fill();}));
    }
    private void renderPreviewInResults(RecompLibrary.Game game) {
        if(results==null||!(results.getChildAt(0) instanceof LinearLayout))return;
        LinearLayout row=(LinearLayout)results.getChildAt(0);
        if(row.getChildCount()==0||!(row.getChildAt(0) instanceof LinearLayout))return;
        LinearLayout preview=(LinearLayout)row.getChildAt(0);
        preview.removeAllViews();renderPreview(preview,game);setBackdrop(game);
    }
    private void renderPreview(LinearLayout box,RecompLibrary.Game game) {
        String logoSource=Artwork.source(game.entry,"logo");
        if(!logoSource.isEmpty()) {
            ImageView logo=new ImageView(ui);logo.setScaleType(ImageView.ScaleType.FIT_START);
            if(ui.isLightAppearance()){logo.setBackground(ui.rounded(MainActivity.NAVY,10));logo.setPadding(ui.dpSize(6),ui.dpSize(6),ui.dpSize(6),ui.dpSize(6));}
            box.addView(logo,new LinearLayout.LayoutParams(-1,ui.dpSize(74)));Artwork.bind(logo,game.entry,"logo");
        }
        box.addView(AppIcons.row(ui,game.name,game.entry.optString("package"),23,MainActivity.INK));
        LinearLayout tags=ui.row();tags.setPadding(0,ui.dpSize(5),0,ui.dpSize(5));box.addView(tags);
        tag(tags,game.entry.optString("platform"));tag(tags,game.entry.optString("type"));
        TextView desc=ui.text(game.entry.optString("description",""),13,MainActivity.MUTED);
        desc.setMaxLines(5);desc.setEllipsize(android.text.TextUtils.TruncateAt.END);box.addView(desc);
        box.setFocusable(true);box.setClickable(true);box.setContentDescription("Open selected game");
        box.setOnClickListener(v->details(game));
        box.setOnFocusChangeListener((v,focused)->{
            GradientDrawable background=ui.rounded(ui.isLightAppearance()?MainActivity.SURFACE:Color.argb(220,10,14,23),18);
            if(focused)background.setStroke(ui.dpSize(2),MainActivity.ORANGE);
            box.setBackground(background);
        });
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
            if(w==0)chooseValue("Build type",availableTypes(),type,value->{type=value;persist("type",type);updateFilterLabel();drawStatusChips(screenWidthDp()>=760);fill();});
            else if(w==1)chooseValue("Device requirements",Arrays.asList(RecompBrowse.COMPATIBILITY),compatibility,value->{compatibility=value;persist("compatibility",value);updateFilterLabel();drawStatusChips(screenWidthDp()>=760);fill();});
            else if(w==2)chooseValue("Sort games",Arrays.asList(RecompBrowse.SORTS),sort,value->{sort=value;persist("sort",value);updateFilterLabel();drawStatusChips(screenWidthDp()>=760);fill();});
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
        sort="Recently updated";status="All";limit=48;
        ui.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit()
                .putString("query",query).putString("platform",platform).putString("type",type)
                .putString("compatibility",compatibility).putString("sort",sort).putString("status",status).apply();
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
        query=p.getString("query","");platform=p.getString("platform","All platforms");
        type=p.getString("type","All types");compatibility=p.getString("compatibility","All builds");
        sort=p.getString("sort","Recently updated");status=p.getString("status","All");
        if(!"All platforms".equals(platform)){
            String normalized=CatalogMerge.platformLabel(CatalogMerge.platform(platform));
            if(!"Other".equals(normalized)&&!normalized.equals(platform)){platform=normalized;p.edit().putString("platform",platform).apply();}
        }
        selectedGame=p.getString("selectedGame","");
        favorites=new HashSet<>(p.getStringSet("favorites",Collections.emptySet()));
        JSONObject aliases=store.state.optJSONObject("recompAliases");
        if(aliases!=null){
            Set<String> canonical=new HashSet<>();for(String id:favorites)canonical.add(aliases.optString(id,id));
            if(!canonical.equals(favorites)){favorites=canonical;p.edit().putStringSet("favorites",favorites).apply();}
            selectedGame=aliases.optString(selectedGame,selectedGame);
        }
        if(!Arrays.asList(RecompBrowse.SORTS).contains(sort))sort="Recently updated";
        if(!Arrays.asList(RecompBrowse.COMPATIBILITY).contains(compatibility))compatibility="All builds";
        if(!Arrays.asList(RecompLibrary.STATUSES).contains(status)){
            status="All";p.edit().putString("status","All").apply();
        }
    }
    private void persist(String key,String value){ui.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(key,value).apply();}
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
            if(state.code==DownloadManager.STATUS_SUCCESSFUL&&(!installed||update))
                card.addView(ui.button(update?"Update":"failed".equals(installState)?"Retry install":"Install",true,()->ui.installRecomp(record)));
            card.addView(ui.button(state.code==DownloadManager.STATUS_RUNNING||state.code==DownloadManager.STATUS_PENDING?"Cancel download":"Remove APK",false,()->
                    new AlertDialog.Builder(ui).setTitle("Remove download?").setMessage("Deletes the downloaded APK, not the installed app.")
                            .setNegativeButton("Keep",null).setPositiveButton("Remove",(d,w)->ui.work("Removing download",()->{downloads.remove(record);return "";})).show()));
        }
    }
    private static String size(long bytes){return bytes<0?"Size unknown":String.format(Locale.ROOT,"%.1f MiB",bytes/(1024.0*1024.0));}
}
