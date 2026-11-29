package app.modport;

import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

/** Renders the real Android Views, not a web approximation of the APK. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NativeAppearanceTest {
    Context context;
    ModStore store;
    File output,artworkFixtures;
    @Before public void seed() throws Exception {
        context=RuntimeEnvironment.getApplication();
        context.getSharedPreferences("recomp_browser",0).edit().clear().putString("sort","Name A–Z").commit();
        context.getSharedPreferences("artwork_health",0).edit().clear().commit();
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class,"SUPPORTED_ABIS",
                new String[]{"arm64-v8a","armeabi-v7a"});
        Shadows.shadowOf(context.getPackageManager()).setApplicationIcon(context.getPackageName(),context.getDrawable(R.drawable.ic_statix));
        new File(context.getFilesDir(),"modport.json").delete();
        new File(context.getFilesDir(),"modport.json.bak").delete();
        store=new ModStore(context);
        store.state.put("catalogVersion",1).put("startPage","Recomps");
        output=new File(System.getProperty("statix.testOutput","build/native-previews"));output.mkdirs();
        File snapshot=new File(System.getProperty("statix.catalogFixture","/nonexistent"));
        artworkFixtures=new File(snapshot.getParentFile(),"artwork-fixtures");
        JSONArray entries=new JSONArray();
        if(snapshot.isFile()) {
            JSONArray catalog=RecompCatalog.parse(new String(Files.readAllBytes(snapshot.toPath()),"UTF-8"));
            Set<String> names=new HashSet<>();
            for(int i=0;i<catalog.length()&&entries.length()<20;i++){
                JSONObject entry=catalog.getJSONObject(i);
                String source=Artwork.source(entry,"cover");
                if(!source.isEmpty()&&new File(new File(snapshot.getParentFile(),"artwork-fixtures"),
                        Artwork.cacheFile(context,source).getName()).isFile()&&names.add(entry.getString("name")))entries.put(entry);
            }
            File fixtures=new File(snapshot.getParentFile(),"artwork-fixtures");
            for(int i=0;i<entries.length();i++)for(String kind:new String[]{"cover","hero","logo"}) {
                String url=Artwork.source(entries.getJSONObject(i),kind);if(url.isEmpty())continue;
                File target=Artwork.cacheFile(context,url),fixture=new File(fixtures,target.getName());
                if(fixture.isFile()){
                    target.getParentFile().mkdirs();
                    Files.copy(fixture.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
                }else if("logo".equals(kind))entries.getJSONObject(i).getJSONObject("art").remove("logo");
                else entries.getJSONObject(i).remove("art"); // Tests never fetch artwork over the network.
            }
        }
        if(entries.length()==0) {
            String[] ids={"0ad-android-releases","720-degrees-pc-port","a-short-hike","adolfheim",
                    "aerofoil","devilutionx","gen1recomp","gen2recomped"};
            for(int i=0;i<ids.length;i++){
                JSONObject entry=new JSONObject().put("id",ids[i]).put("gameId",ids[i])
                        .put("name","Sample game "+i).put("platform",i==6?"Game Boy":i==7?"Game Boy Color":"PC")
                        .put("type","recomp").put("package","com.example.game"+i)
                        .put("version","v1.0").put("repo","author/game"+i).put("art",new JSONObject())
                        .put("url","https://github.com/author/game"+i+"/releases/download/v1.0/game.apk")
                        .put("sha256","0000000000000000000000000000000000000000000000000000000000000000");
                entry.put("name",EnglishCatalog.title(entry,entry.getString("name")));
                seedOfflineCover(entry,i);entries.put(entry);
            }
        }
        // An explicit empty art object keeps fixture-only rendering from triggering a catalog refresh.
        for(int i=0;i<entries.length();i++){
            if(!entries.getJSONObject(i).has("art"))entries.getJSONObject(i).put("art",new JSONObject());
            if(!entries.getJSONObject(i).has("downloads"))entries.getJSONObject(i).put("downloads",-1);
        }
        store.state.put("recomps",entries).put("recompFetchedAt",System.currentTimeMillis());store.save();
    }
    private void seedOfflineCover(JSONObject entry,int index) throws Exception {
        String url=Artwork.source(entry,"cover");assertFalse("Offline UI fixture needs an approved artwork identity",url.isEmpty());
        File target=Artwork.cacheFile(context,url);target.getParentFile().mkdirs();
        Bitmap cover=Bitmap.createBitmap(180,270,Bitmap.Config.ARGB_8888);
        cover.eraseColor(Color.rgb(35+index*18,55+index*12,85+index*10));
        Canvas canvas=new Canvas(cover);Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        ink.setColor(Color.WHITE);ink.setTextSize(28);canvas.drawText("Sample "+index,15,140,ink);
        try(OutputStream out=new FileOutputStream(target)){assertTrue(cover.compress(Bitmap.CompressFormat.PNG,100,out));}
        cover.recycle();
    }
    @After public void finishPendingArtworkBeforeRobolectricResetsItsLooper() throws Exception {
        // Decode callbacks must not be stranded when Robolectric resets the main
        // queue between tests. This matters now that full-resolution images can
        // exceed the memory cache; disk-only images must remain testable too.
        java.util.concurrent.ExecutorService pool=org.robolectric.util.ReflectionHelpers.getStaticField(Artwork.class,"POOL");
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(3),release=new java.util.concurrent.CountDownLatch(1);
        for(int i=0;i<3;i++)pool.submit(()->{ready.countDown();try{release.await(5,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}});
        try{assertTrue("Offline artwork decodes should finish promptly",ready.await(5,java.util.concurrent.TimeUnit.SECONDS));}
        finally{release.countDown();}
        finishLocalCovers();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    private void finishLocalCovers() throws Exception {
        java.util.concurrent.ExecutorService pool=org.robolectric.util.ReflectionHelpers.getStaticField(RomArtwork.class,"LOCAL");
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(2),release=new java.util.concurrent.CountDownLatch(1);
        for(int i=0;i<2;i++)pool.submit(()->{ready.countDown();try{release.await(5,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}});
        try{assertTrue(ready.await(5,java.util.concurrent.TimeUnit.SECONDS));}finally{release.countDown();}
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void navigationKeepsItsSlotsWhileTheHighlightMoves() throws Exception {
        MainActivity activity=browser();
        View root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        View nav=root.findViewWithTag("mainNavigationBar");LinearLayout slots=root.findViewWithTag("mainNavigation");
        assertEquals(5,slots.getChildCount());assertNull(findText(slots,"Games"));assertNull(findText(slots,"ROMs"));
        int[] before=new int[2];nav.getLocationOnScreen(before);
        int[] lefts=new int[5];for(int i=0;i<5;i++)lefts[i]=slots.getChildAt(i).getLeft();
        float old=nav.findViewWithTag("navigationHighlight").getTranslationX();
        findText(slots,"Settings").performClick();
        root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        assertSame(nav,root.findViewWithTag("mainNavigationBar"));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300));
        int[] after=new int[2];nav.getLocationOnScreen(after);assertArrayEquals(before,after);
        for(int i=0;i<5;i++)assertEquals(lefts[i],slots.getChildAt(i).getLeft());
        assertTrue(nav.findViewWithTag("navigationHighlight").getTranslationX()>old);
        activity.navigate("Recomps");layout(activity.findViewById(android.R.id.content),1920,1080);
        View search=findDescription(activity.findViewById(android.R.id.content),"Search"),refresh=findDescription(activity.findViewById(android.R.id.content),"Refresh catalog");
        assertTrue(search.getWidth()>refresh.getWidth());assertTrue(search.getLeft()<refresh.getLeft());
        findDescription(activity.findViewById(android.R.id.content),"Tools").performClick();
        android.app.AlertDialog dialog=(android.app.AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertEquals(2,dialog.getListView().getAdapter().getCount());dialog.dismiss();activity.finish();
    }
    @Test public void downloadedInstalledGamesOfferOpenInsteadOfInstall() throws Exception {
        JSONObject entry=new JSONObject(store.recomps().getJSONObject(0).toString()).put("package",context.getPackageName()).put("signer","");
        RecompDownloads downloads=new RecompDownloads(context,store);downloads.enqueue(entry);
        JSONObject record=store.recompDownloads().getJSONObject(0);record.put("autoInstall","opened");store.save();
        android.app.DownloadManager manager=(android.app.DownloadManager)context.getSystemService(Context.DOWNLOAD_SERVICE);
        Shadows.shadowOf(Shadows.shadowOf(manager).getRequest(record.getLong("downloadId"))).setStatus(android.app.DownloadManager.STATUS_SUCCESSFUL);
        assertTrue(downloads.isInstalled(record));assertFalse(downloads.hasDownloadedUpdate(record));
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Downloads");
        render(activity,"downloads-installed-state",1920,1080);
        View card=activity.findViewById(android.R.id.content).findViewWithTag("download:"+record.getLong("downloadId"));
        assertNotNull(findText(card,"Open"));assertNull(findText(card,"Install"));assertNull(findText(card,"Installer opened"));
        assertNotNull(findText(card,"Remove APK"));activity.finish();
    }
    @Test public void emulatorGridShowsIconsAndNamesAndLaunchesWholeTiles() throws Exception {
        org.robolectric.shadows.ShadowPackageManager pm=Shadows.shadowOf(context.getPackageManager());
        for(int i=0;i<6;i++){
            String pkg="test.emulator"+i;
            android.content.pm.PackageInfo info=new android.content.pm.PackageInfo();info.packageName=pkg;
            info.applicationInfo=new android.content.pm.ApplicationInfo();info.applicationInfo.packageName=pkg;
            info.applicationInfo.nonLocalizedLabel="Emulator "+(i+1);info.applicationInfo.enabled=true;pm.installPackage(info);
            pm.setApplicationIcon(pkg,context.getDrawable(R.drawable.ic_statix));
            android.content.pm.ResolveInfo resolve=new android.content.pm.ResolveInfo();resolve.isDefault=true;
            resolve.activityInfo=new android.content.pm.ActivityInfo();resolve.activityInfo.packageName=pkg;resolve.activityInfo.name=pkg+".Main";
            resolve.activityInfo.applicationInfo=info.applicationInfo;resolve.activityInfo.enabled=true;resolve.activityInfo.exported=true;
            android.content.Intent launch=new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
            pm.addResolveInfoForIntent(launch,resolve);pm.addResolveInfoForIntent(new android.content.Intent(launch).setPackage(pkg),resolve);
            store.emulators().put(pkg);
        }
        store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Emulators");
        boolean portrait=context.getResources().getConfiguration().screenWidthDp<600;
        render(activity,portrait?"emulator-carousel-portrait":"emulator-carousel",portrait?822:1920,portrait?1782:1080);View root=activity.findViewById(android.R.id.content);
        HorizontalGameShelf grid=root.findViewWithTag("emulatorShelf");assertNotNull(grid);assertEquals(6,grid.itemCount());
        assertNull(root.findViewWithTag("emulatorGrid"));assertTrue(grid.getChildCount()<6);
        assertNull(findText(root,"Open"));assertNull(findText(root,"Remove shortcut"));assertNull(findText(root,"ROM collection"));
        View first=grid.findViewWithTag("emulator:test.emulator0");assertNotNull(first);
        View second=grid.findViewWithTag("emulator:test.emulator1");
        assertEquals(first.getTop(),second.getTop());assertTrue(second.getLeft()>first.getLeft());
        ArrayList<ImageView> images=new ArrayList<>();findImages(grid,images);assertEquals(grid.getChildCount(),images.size());
        for(ImageView image:images)assertNotNull(image.getDrawable());
        assertTrue(first.isFocusable());assertTrue(first.performClick());
        android.content.Intent launched=Shadows.shadowOf(activity).getNextStartedActivity();
        assertNotNull(launched);assertEquals("test.emulator0",launched.getComponent().getPackageName());
        assertTrue(first.performLongClick());
        android.app.AlertDialog options=(android.app.AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertEquals("Remove shortcut",options.getListView().getAdapter().getItem(0));options.dismiss();
        grid.scrollToPosition(5);layout(root,portrait?822:1920,portrait?1782:1080);
        grid.focusIndex(5);layout(root,portrait?822:1920,portrait?1782:1080);assertEquals(5,grid.selectedIndex());
        activity.navigate("Home");activity.navigate("Emulators");root=activity.findViewById(android.R.id.content);
        layout(root,portrait?822:1920,portrait?1782:1080);
        grid=root.findViewWithTag("emulatorShelf");assertEquals(5,grid.selectedIndex());
        android.os.Bundle saved=new android.os.Bundle();activity.onSaveInstanceState(saved);activity.finish();
        activity=Robolectric.buildActivity(MainActivity.class).setup(saved).get();assertEquals("Emulators",activity.currentTab());
        root=activity.findViewById(android.R.id.content);layout(root,portrait?822:1920,portrait?1782:1080);
        grid=root.findViewWithTag("emulatorShelf");assertEquals(5,grid.selectedIndex());activity.finish();
    }
    @Test @Config(qualifiers="w411dp-h891dp-port-xhdpi")
    public void portraitEmulatorsRetainIconsAndLaunchSelection() throws Exception {
        emulatorGridShowsIconsAndNamesAndLaunchesWholeTiles();
    }
    @Test public void landscapeScreensRenderRealNativeViews() throws Exception {
        MainActivity activity=browser();
        for(String tab:new String[]{"Home","Recomps","Emulators","Downloads","Settings","Library"}) {
            activity.navigate(tab);
            render(activity,tab.toLowerCase(Locale.ROOT)+"-landscape",1920,1080);
            assertNotNull(findText(activity.findViewById(android.R.id.content),"STATIX"));
        }
        activity.finish();
    }
    @Test @Config(qualifiers="w411dp-h891dp-port-xhdpi")
    public void portraitCatalogAndHomeRender() throws Exception {
        MainActivity activity=browser();
        for(String tab:new String[]{"Home","Recomps"}) {
            activity.navigate(tab);render(activity,tab.toLowerCase(Locale.ROOT)+"-portrait",822,1782);
        }
        activity.finish();
    }
    @Test public void savedLightModeRendersAlongsideDefaultDarkMode() throws Exception {
        store.state.put("appearance","light");store.save();
        MainActivity activity=browser();
        assertTrue(activity.isLightAppearance());
        for(String tab:new String[]{"Home","Recomps","Emulators","Downloads","Settings"}){
            activity.navigate(tab);render(activity,tab.toLowerCase(Locale.ROOT)+"-light-landscape",1920,1080);
        }
        activity.finish();
    }
    @Test public void landscapeHasVisibleArtworkTilesAndControllerFocus() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Recomps");
        View root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        List<ImageView> images=new ArrayList<>();findImages(root,images);
        assertTrue("Expected large cover images without per-game icon badges",images.size()>=5);
        boolean visibleTile=false;
        for(ImageView image:images) {
            Rect bounds=new Rect();
            if(image.getHeight()>120&&image.getGlobalVisibleRect(bounds)&&bounds.height()>=image.getHeight()-4)visibleTile=true;
        }
        assertTrue("A complete artwork tile must be visible without scrolling",visibleTile);
        if(new File(System.getProperty("statix.catalogFixture","/nonexistent")).isFile()){
            int realCovers=0;
            for(int attempt=0;attempt<40;attempt++){
                Shadows.shadowOf(Looper.getMainLooper()).idle();realCovers=0;
                layout(root,1920,1080);images.clear();findImages(root,images);
                for(ImageView image:images){
                    Rect bounds=new Rect();
                    if(image.getHeight()>120&&image.getHeight()>image.getWidth()
                            &&image.getDrawable() instanceof android.graphics.drawable.BitmapDrawable
                            &&image.getGlobalVisibleRect(bounds)&&bounds.height()>=image.getHeight()-4)realCovers++;
                }
                if(realCovers>=4)break;Thread.sleep(25);
            }
            render(root,"visible-artwork-landscape",1920,1080);
            assertTrue("Visible covers must contain real decoded art, not just title placeholders; decoded="+realCovers,realCovers>=4);
        }
        View tools=findDescription(root,"Tools");assertNotNull(tools);assertTrue(tools.isFocusable());
        assertTrue(tools.requestFocusFromTouch());assertTrue(tools.hasFocus());
        activity.navigate("Home");activity.finish();
    }
    @Test public void everyPageIsReachableFromTheRecompBottomNavigation() throws Exception {
        MainActivity activity=browser();
        for(String destination:new String[]{"Home","Emulators","Downloads","Settings","Recomps"}){
            View root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
            View navigation=root.findViewWithTag("mainNavigation");assertNotNull(navigation);
            TextView button=findText(navigation,destination);assertNotNull(button);
            Rect bounds=new Rect();assertTrue(button.getGlobalVisibleRect(bounds));
            assertTrue(bounds.bottom<=1080);assertTrue(button.performClick());
            root=activity.findViewById(android.R.id.content);
            assertEquals("active",findText(root.findViewWithTag("mainNavigation"),destination).getTag());
            assertNotNull(findText(root,"STATIX"));
            findText(root.findViewWithTag("mainNavigation"),"Recomps").performClick();
        }
        activity.finish();
    }
    @Test public void scrollingGivesCoversMoreRoomAndRestoresNavigationOnTheWayBack() throws Exception {
        verifyScrollChrome(1920,1080,"recomps-expanded-landscape","recomps-compact-landscape");
    }
    @Test @Config(qualifiers="w411dp-h891dp-port-xhdpi")
    public void portraitScrollingAlsoReclaimsTheNavigationSpace() throws Exception {
        verifyScrollChrome(822,1782,"recomps-expanded-portrait","recomps-compact-portrait");
    }
    private void verifyScrollChrome(int width,int height,String expanded,String compact) throws Exception {
        MainActivity activity=browser();
        View root=activity.findViewById(android.R.id.content);layout(root,width,height);
        View header=root.findViewWithTag("recompCollapsibleHeader");
        View navigation=root.findViewWithTag("mainNavigationBar");
        View viewport=root.findViewWithTag("recompViewport");
        View toggle=root.findViewWithTag("recompChromeToggle");
        HorizontalGameShelf scroll=root.findViewWithTag("recompShelf");
        assertNotNull(scroll);int originalHeight=viewport.getHeight();
        render(root,expanded,width,height);
        scroll.smoothScrollBy(activity.dpSize(100),0);settleChrome(root,width,height);
        assertEquals(View.VISIBLE,header.getVisibility());assertEquals(View.VISIBLE,navigation.getVisibility());
        assertEquals(originalHeight,viewport.getHeight());
        toggle.performClick();settleChrome(root,width,height);
        assertEquals(View.GONE,header.getVisibility());assertEquals(View.GONE,navigation.getVisibility());
        assertTrue(toggle.isShown());assertTrue(root.findViewWithTag("recompPlatformSelector").isShown());
        assertTrue("Collapsing chrome must actually enlarge the grid",viewport.getHeight()-originalHeight>=activity.dpSize(100));
        System.out.println("Recomp viewport "+width+"x"+height+": "+originalHeight+" -> "+viewport.getHeight()+" pixels.");
        render(root,compact,width,height);
        // Even at the bottom, layout clamping must not count as scrolling back up.
        scroll.smoothScrollBy(activity.dpSize(100),0);settleChrome(root,width,height);
        assertEquals(View.GONE,header.getVisibility());
        toggle.performClick();settleChrome(root,width,height);
        assertEquals(View.VISIBLE,header.getVisibility());assertEquals(View.VISIBLE,navigation.getVisibility());
        assertEquals(originalHeight,viewport.getHeight());
        // The always-visible button, Back and the controller's Start key prevent a hidden-navigation trap.
        toggle.performClick();settleChrome(root,width,height);assertEquals(View.GONE,navigation.getVisibility());
        activity.onBackPressed();settleChrome(root,width,height);
        assertFalse(activity.isFinishing());assertEquals(View.VISIBLE,navigation.getVisibility());
        for(int i=0;i<2;i++){
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_START));
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BUTTON_START));
            settleChrome(root,width,height);
            assertEquals(i==0?View.GONE:View.VISIBLE,navigation.getVisibility());
        }
        toggle.performClick();settleChrome(root,width,height);
        toggle.performClick();settleChrome(root,width,height);
        assertEquals(View.VISIBLE,navigation.getVisibility());
        toggle.performClick();settleChrome(root,width,height);
        activity.navigate("Settings");
        root=activity.findViewById(android.R.id.content);layout(root,width,height);
        assertEquals(View.VISIBLE,root.findViewWithTag("mainNavigationBar").getVisibility());
        activity.navigate("Recomps");
        root=activity.findViewById(android.R.id.content);layout(root,width,height);
        assertEquals(View.VISIBLE,root.findViewWithTag("recompCollapsibleHeader").getVisibility());
        assertEquals(View.VISIBLE,root.findViewWithTag("mainNavigationBar").getVisibility());
        activity.finish();
    }
    private void settleChrome(View root,int width,int height){
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400));
        layout(root,width,height);Shadows.shadowOf(Looper.getMainLooper()).idle();layout(root,width,height);
    }
    @Test public void centeredStatusTabsSitAboveAButtonWhoseChoiceBelongsToThisTask() throws Exception {
        MainActivity activity=browser();
        View root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        LinearLayout tabs=root.findViewWithTag("recompStatusTabs");
        TextView selector=root.findViewWithTag("recompPlatformSelector");
        assertNotNull(tabs);assertNotNull(selector);assertEquals(4,tabs.getChildCount());
        int[] position=new int[2],subtitlePosition=new int[2];tabs.getLocationOnScreen(position);
        selector.getLocationOnScreen(subtitlePosition);
        assertTrue(subtitlePosition[1]>=position[1]+tabs.getHeight());
        int contentCenter=position[0]+(tabs.getChildAt(0).getLeft()+tabs.getChildAt(tabs.getChildCount()-1).getRight())/2;
        assertEquals(960,contentCenter,20);
        assertTrue(selector instanceof Button);assertTrue(selector.isFocusable());assertEquals("Platform: All  ▾",selector.getText().toString());
        selector.performClick();
        android.app.AlertDialog dialog=(android.app.AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        ListView choices=dialog.getListView();String wanted=store.recomps().getJSONObject(0).getString("platform");
        int selected=-1;
        for(int i=0;i<choices.getAdapter().getCount();i++)
            if(wanted.equals(choices.getAdapter().getItem(i).toString()))selected=i;
        assertTrue(selected>=0);choices.performItemClick(null,selected,selected);
        selector=activity.findViewById(android.R.id.content).findViewWithTag("recompPlatformSelector");
        assertEquals("Platform: "+wanted+"  ▾",selector.getText().toString());
        assertFalse(context.getSharedPreferences("recomp_browser",0).contains("platform"));
        assertTrue(context.getSharedPreferences("recomp_browser",0).contains("sort"));
        activity.navigate("Settings");activity.navigate("Recomps");
        selector=activity.findViewById(android.R.id.content).findViewWithTag("recompPlatformSelector");
        assertEquals("Platform: "+wanted+"  ▾",selector.getText().toString());activity.finish();
    }
    @Test public void installedGameTilesKeepTheirAppIconsAndLaunchActions() throws Exception {
        org.robolectric.shadows.ShadowPackageManager pm=Shadows.shadowOf(context.getPackageManager());
        for(int i=0;i<2;i++) {
            android.content.pm.PackageInfo pkg=new android.content.pm.PackageInfo();
            pkg.packageName="com.example.installedgame"+i;pkg.versionName="1.0";
            pkg.applicationInfo=new android.content.pm.ApplicationInfo();
            pkg.applicationInfo.packageName=pkg.packageName;pkg.applicationInfo.nonLocalizedLabel="Installed game "+i;
            pkg.applicationInfo.category=android.content.pm.ApplicationInfo.CATEGORY_GAME;
            pkg.applicationInfo.enabled=true;pm.installPackage(pkg);
            pm.setApplicationIcon(pkg.packageName,context.getDrawable(R.drawable.ic_statix));
            android.content.pm.ResolveInfo launch=new android.content.pm.ResolveInfo();
            launch.activityInfo=new android.content.pm.ActivityInfo();
            launch.activityInfo.packageName=pkg.packageName;launch.activityInfo.name=pkg.packageName+".Main";
            launch.activityInfo.applicationInfo=pkg.applicationInfo;
            pm.addResolveInfoForIntent(new android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER),launch);
        }
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Games");
        View root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        assertNotNull(findText(root,"Installed game 0"));assertNotNull(findText(root,"Installed game 1"));
        List<ImageView> icons=new ArrayList<>();findImages(root,icons);assertTrue(icons.size()>=3);
        assertNull(findText(root,"Open"));assertNull(findText(root,"Mods"));
        assertNotNull(findText(root,"Installed"));assertNull(findText(root,"Jump back in"));assertNull(findText(root,"Catalog"));
        for(int i=0;i<2;i++){
            View tile=root.findViewWithTag("installed:com.example.installedgame"+i);
            assertNotNull(tile);assertTrue(tile.isClickable());assertTrue(tile.isFocusable());
        }
        activity.finish();
    }
    @Test public void gameDetailsUseAFullWindowAndKeepInstallAndRequirementsVisible() throws Exception {
        MainActivity activity=browser();
        View card=findCard(activity.findViewById(android.R.id.content));assertNotNull(card);card.performClick();
        android.app.Dialog details=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(details);assertEquals(-1,details.getWindow().getAttributes().width);
        View root=details.getWindow().getDecorView();
        render(root,"details-landscape",1920,1080);
        assertNotNull(findText(root,"Requirements"));assertNotNull(findText(root,"Project page"));
        assertFalse(hasText(root,"Device check:"));
        assertFalse(hasText(root,"performance rating"));
        assertFalse(hasText(root,"Android and CPU architecture only"));
        assertNotNull(findDescription(root,"Back to library"));
        View poster=root.findViewWithTag("recompPortraitCover");
        ScrollView scroll=root.findViewWithTag("recompDetailsScroll");assertNotNull(poster);assertNotNull(scroll);
        View ancestor=poster;
        while(ancestor.getParent() instanceof View){assertFalse(ancestor instanceof ScrollView);ancestor=(View)ancestor.getParent();}
        int[] before=new int[2],after=new int[2];poster.getLocationOnScreen(before);
        int range=scroll.getChildAt(0).getHeight()-scroll.getHeight();assertTrue("Details must overflow independently",range>0);
        scroll.scrollTo(0,range);Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(scroll.getScrollY()>0);poster.getLocationOnScreen(after);assertArrayEquals(before,after);
        render(root,"details-scrolled-landscape",1920,1080);
        details.dismiss();activity.finish();
    }
    @Test @Config(qualifiers="es-rES-w960dp-h540dp-land-xhdpi")
    public void appResourcesStayEnglishOnASpanishDevice() throws Exception {
        MainActivity activity=browser();
        assertEquals("en",activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
        activity.finish();
    }
    @Test @Config(qualifiers="w411dp-h891dp-port-xhdpi")
    public void portraitDetailsKeepTheCoverBesideTheScrollArea() throws Exception {
        MainActivity activity=browser();
        findCard(activity.findViewById(android.R.id.content)).performClick();
        android.app.Dialog details=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View root=details.getWindow().getDecorView();render(root,"details-portrait",822,1782);
        View poster=root.findViewWithTag("recompPortraitCover"),scroll=root.findViewWithTag("recompDetailsScroll");
        assertTrue(scroll.getLeft()>poster.getRight());assertTrue(scroll.getWidth()>poster.getWidth());
        details.dismiss();activity.finish();
    }
    @Test public void lightLibraryUsesALightBackdropTint() throws Exception {
        store.state.put("appearance","light");store.save();
        MainActivity activity=browser();
        View shade=activity.findViewById(android.R.id.content).findViewWithTag("libraryTint");
        assertNotNull(shade);
        int tint=((android.graphics.drawable.ColorDrawable)shade.getBackground()).getColor();
        assertTrue(Color.luminance(tint)>.6);activity.finish();
    }
    @Test public void englishTitlesAndReviewedCoversReplaceSpanishCachedPresentation() throws Exception {
        JSONArray records=new JSONArray();
        String[][] cases={{"gen1recomp","Pokémon Rojo y Azul","Pokémon Red & Blue"},
                {"gen2recomped","Pokémon Oro y Plata","Pokémon Gold & Silver"},
                {"devilutionx","Diablo y Hellfire","Diablo & Hellfire"},
                {"unreviewed-example","English title poster","English title poster"}};
        for(String[] value:cases){
            JSONObject entry=new JSONObject().put("id",value[0]+"#author/game").put("gameId",value[0])
                    .put("name",value[1]).put("platform","Other").put("type","recomp")
                    .put("art",new JSONObject().put("cover","https://cdn2.steamgriddb.com/grid/spanish.png"))
                    .put("downloads",-1).put("addedAt","").put("repo","author/game");
            records.put(entry);
            String url=Artwork.source(entry,"cover");
            if(!url.isEmpty()){
                File target=Artwork.cacheFile(context,url);
                File fixture=new File(artworkFixtures,target.getName());
                target.getParentFile().mkdirs();
                if(fixture.isFile())Files.copy(fixture.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
                else seedOfflineCover(entry,records.length());
            }
        }
        store.state.put("recomps",records).put("showUnavailableArtwork",true);store.save();
        MainActivity activity=browser();
        render(activity,"english-only-catalog",1920,1080);
        View root=activity.findViewById(android.R.id.content);
        HorizontalGameShelf shelf=root.findViewWithTag("recompShelf");Set<String> visibleTitles=new HashSet<>();
        for(int i=0;i<shelf.itemCount();i++){
            shelf.focusIndex(i);layout(root,1920,1080);
            visibleTitles.add(((TextView)root.findViewWithTag("recompSelectedTitle")).getText().toString());
        }
        for(String[] value:cases)assertTrue("Every selected title must be English: "+value[2],visibleTitles.contains(value[2]));
        assertFalse(hasText(root,"Rojo y Azul"));assertFalse(hasText(root,"Oro y Plata"));
        assertFalse(hasText(root,"Diablo y Hellfire"));activity.finish();
    }
    @Test public void originalOcarinaCoverFitsCompletelyOnTheDetailsPage() throws Exception {
        File snapshot=new File(System.getProperty("statix.catalogFixture","/nonexistent"));
        Assume.assumeTrue(snapshot.isFile());
        JSONArray all=RecompCatalog.parse(new String(Files.readAllBytes(snapshot.toPath()),"UTF-8"));
        JSONObject original=null;
        for(int i=0;i<all.length();i++)if("soh".equals(all.getJSONObject(i).optString("gameId"))){original=all.getJSONObject(i);break;}
        assertNotNull(original);String url=Artwork.source(original,"cover");
        File target=Artwork.cacheFile(context,url),fixture=new File(new File(output.getParentFile(),"artwork-fixtures"),target.getName());
        assertTrue(fixture.isFile());target.getParentFile().mkdirs();Files.copy(fixture.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
        store.state.put("recomps",new JSONArray().put(original)).put("recompFetchedAt",System.currentTimeMillis());store.save();
        MainActivity activity=browser();
        render(activity,"ocarina-n64-library",1920,1080);
        findCard(activity.findViewById(android.R.id.content)).performClick();
        android.app.Dialog details=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View root=details.getWindow().getDecorView();render(root,"ocarina-n64-details",1920,1080);
        ImageView cover=root.findViewWithTag("recompPortraitCover");assertTrue(cover instanceof CoverView);
        assertEquals(ImageView.ScaleType.FIT_START,cover.getScaleType());
        assertTrue(cover.getHeight()<root.getHeight()-100);
        android.graphics.drawable.Drawable image=cover.getDrawable();
        RectF fitted=new RectF(0,0,image.getIntrinsicWidth(),image.getIntrinsicHeight());cover.getImageMatrix().mapRect(fitted);
        assertTrue(fitted.left>=-1&&fitted.top>=-1&&fitted.right<=cover.getWidth()+1&&fitted.bottom<=cover.getHeight()+1);
        details.dismiss();activity.finish();
    }
    @Test public void completeFittedArtworkHasRoundedImageCorners() {
        CoverView image=new CoverView(context);Bitmap source=Bitmap.createBitmap(100,150,Bitmap.Config.ARGB_8888);
        source.eraseColor(Color.RED);image.setImageBitmap(source);
        image.measure(View.MeasureSpec.makeMeasureSpec(200,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY));
        image.layout(0,0,200,300);
        Bitmap result=Bitmap.createBitmap(200,300,Bitmap.Config.ARGB_8888);image.draw(new Canvas(result));
        assertEquals(0,Color.alpha(result.getPixel(0,0)));assertEquals(0,Color.alpha(result.getPixel(199,299)));
        assertEquals(Color.RED,result.getPixel(100,150));result.recycle();source.recycle();
    }
    @Test public void homeShowsInstalledPortsWithoutTheAndroidGameFlagAndLaunchesThem() throws Exception {
        String pkg="com.example.nativeport";JSONObject known=store.recomps().getJSONObject(0);
        known.put("package",pkg);store.save();
        android.content.pm.ApplicationInfo app=new android.content.pm.ApplicationInfo();
        app.packageName=pkg;app.name=known.getString("name");app.nonLocalizedLabel=known.getString("name");app.enabled=true;
        app.category=android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED;
        android.content.pm.ActivityInfo activityInfo=new android.content.pm.ActivityInfo();
        activityInfo.name=pkg+".Main";activityInfo.packageName=pkg;activityInfo.applicationInfo=app;activityInfo.enabled=true;activityInfo.exported=true;
        android.content.pm.PackageInfo info=new android.content.pm.PackageInfo();
        info.packageName=pkg;info.applicationInfo=app;info.versionName="1.0";info.activities=new android.content.pm.ActivityInfo[]{activityInfo};
        org.robolectric.shadows.ShadowPackageManager pm=Shadows.shadowOf(context.getPackageManager());pm.installPackage(info);
        pm.setApplicationIcon(pkg,context.getDrawable(android.R.drawable.ic_media_play));
        android.content.pm.ResolveInfo resolve=new android.content.pm.ResolveInfo();resolve.activityInfo=activityInfo;
        android.content.Intent launcher=new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
        pm.addResolveInfoForIntent(launcher,resolve);
        pm.addResolveInfoForIntent(new android.content.Intent(launcher).setPackage(pkg),resolve);
        assertNotNull("The installed test package must expose a launcher",context.getPackageManager().getLaunchIntentForPackage(pkg));
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Home");
        render(activity,"home-installed-ports",1920,1080);View root=activity.findViewById(android.R.id.content);
        View installed=root.findViewWithTag("installed:"+pkg);assertNotNull(installed);
        assertNotNull(findText(installed,known.getString("name")));assertNull(findText(root,"FEATURED"));
        assertNotNull(root.findViewWithTag("dashboardDownloads"));assertNull(findText(installed,"Open"));
        assertTrue(findText(installed,known.getString("name")).getTextSize()>=activity.dpSize(22));
        assertTrue(installed.performClick());
        android.content.Intent launched=Shadows.shadowOf(activity).getNextStartedActivity();
        assertNotNull(launched);assertEquals(pkg,launched.getComponent().getPackageName());activity.finish();
    }
    @Test public void bumpersNavigateFixedPagesOncePerPressAndWrap() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Home");
        View navigation=activity.findViewById(android.R.id.content).findViewWithTag("mainNavigationBar");
        for(int i=1;i<=BottomNavigation.PAGES.length;i++){
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_R1));
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BUTTON_R1));
            String wanted=BottomNavigation.PAGES[i%BottomNavigation.PAGES.length];
            assertEquals(wanted,activity.currentTab());
            View root=activity.findViewById(android.R.id.content);assertSame(navigation,root.findViewWithTag("mainNavigationBar"));
            assertEquals("active",findText(root.findViewWithTag("mainNavigation"),wanted).getTag());
        }
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_R1));
        activity.dispatchKeyEvent(new KeyEvent(0,0,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_R1,1));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BUTTON_R1));
        assertEquals("Recomps",activity.currentTab());
        for(int i=0;i<2;i++){
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_L1));
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BUTTON_L1));
        }
        assertEquals("Settings",activity.currentTab());
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_R2));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BUTTON_R2));
        assertEquals("Settings",activity.currentTab());
        org.robolectric.util.ReflectionHelpers.setField(activity,"busy",true);
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_L1));
        assertEquals("Settings",activity.currentTab());
        org.robolectric.util.ReflectionHelpers.setField(activity,"busy",false);activity.finish();
    }
    @Test public void removedHomeSectionsCannotReturnThroughCustomization() throws Exception {
        store.dashboard().put("quickActions",true).put("recomps",true);store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Home");
        View root=activity.findViewById(android.R.id.content);
        assertNull(findText(root,"Jump back in"));assertNull(findText(root,"Catalog"));
        findText(root,"Customize dashboard").performClick();
        android.app.AlertDialog dialog=(android.app.AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        ListAdapter choices=dialog.getListView().getAdapter();assertEquals(3,choices.getCount());
        for(int i=0;i<choices.getCount();i++){
            assertFalse(choices.getItem(i).toString().equals("Catalog"));assertFalse(choices.getItem(i).toString().equals("Quick actions"));
        }
        dialog.dismiss();activity.finish();
    }
    @Test public void removedInstalledFilterMigratesBackToAll() throws Exception {
        context.getSharedPreferences("recomp_browser",0).edit().putString("status","Installed").commit();
        MainActivity activity=browser();
        render(activity,"recomps-without-installed-filter",1920,1080);
        assertFalse(context.getSharedPreferences("recomp_browser",0).contains("status"));
        assertFalse(Arrays.asList(RecompLibrary.STATUSES).contains("Installed"));activity.finish();
    }
    @Test public void blackUsesItsOriginalXboxCover() throws Exception {
        File snapshot=new File(System.getProperty("statix.catalogFixture","/nonexistent"));Assume.assumeTrue(snapshot.isFile());
        JSONArray all=RecompCatalog.parse(new String(Files.readAllBytes(snapshot.toPath()),"UTF-8"));JSONObject black=null;
        for(int i=0;i<all.length();i++)if("black-android".equals(all.getJSONObject(i).optString("gameId"))){black=all.getJSONObject(i);break;}
        assertNotNull(black);String url=Artwork.source(black,"cover");assertTrue(url.contains("Microsoft_-_Xbox"));assertTrue(url.contains("Black%20%28USA%29"));
        File target=Artwork.cacheFile(context,url),fixture=new File(new File(output.getParentFile(),"artwork-fixtures"),target.getName());
        target.getParentFile().mkdirs();Files.copy(fixture.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
        store.state.put("recomps",new JSONArray().put(black));store.save();
        MainActivity activity=browser();
        render(activity,"black-xbox-library",1920,1080);findCard(activity.findViewById(android.R.id.content)).performClick();
        android.app.Dialog details=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        render(details.getWindow().getDecorView(),"black-xbox-details",1920,1080);details.dismiss();activity.finish();
    }
    @Test public void artworkSettingRevealsHiddenListingsWithoutDeletingThem() throws Exception {
        JSONArray entries=store.recomps();
        JSONObject missing=new JSONObject(entries.getJSONObject(0).toString()).put("id","missing-art#author/game")
                .put("gameId","missing-art").put("name","Missing artwork test").put("art",new JSONObject());
        entries.put(missing);int total=entries.length();store.save();
        MainActivity activity=browser();
        View root=activity.findViewById(android.R.id.content);render(root,"artwork-hidden-default",1920,1080);
        assertNull(findText(root,"Missing artwork test"));
        JSONObject broken=entries.getJSONObject(0);String title=broken.getString("name"),url=Artwork.source(broken,"cover");
        android.util.LruCache<String,Bitmap> cache=org.robolectric.util.ReflectionHelpers.getStaticField(Artwork.class,"MEMORY");
        for(int i=0;i<40&&cache.get(url)==null;i++){Thread.sleep(25);Shadows.shadowOf(Looper.getMainLooper()).idle();}
        Shadows.shadowOf(Looper.getMainLooper()).idle();Artwork.outcome(context,url,false);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400));layout(root,1920,1080);
        assertNull("Known failed cover must disappear from the grid",findText(root,title));
        activity.navigate("Settings");root=activity.findViewById(android.R.id.content);
        Switch control=root.findViewWithTag("showUnavailableArtwork");assertNotNull(control);assertFalse(control.isChecked());
        control.setChecked(true);assertTrue(new ModStore(context).showUnavailableArtwork());
        activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        HorizontalGameShelf revealed=root.findViewWithTag("recompShelf");
        assertNotNull(revealed);int missingPosition=revealed.positionOf("missing-art");assertTrue(missingPosition>=0);
        revealed.scrollToPosition(missingPosition);layout(root,1920,1080);revealed.focusIndex(missingPosition);
        Shadows.shadowOf(Looper.getMainLooper()).idle();layout(root,1920,1080);
        assertNotNull(findText(root,"Missing artwork test"));
        activity.navigate("Settings");root=activity.findViewById(android.R.id.content);
        layout(root,1920,1080);View artworkSwitch=root.findViewWithTag("showUnavailableArtwork");
        artworkSwitch.requestRectangleOnScreen(new Rect(0,0,artworkSwitch.getWidth(),artworkSwitch.getHeight()),true);
        render(root,"artwork-setting",1920,1080);
        ((Switch)root.findViewWithTag("showUnavailableArtwork")).setChecked(false);
        activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        assertNull(findText(root,"Missing artwork test"));
        assertEquals(total,new ModStore(context).recomps().length());assertFalse(new ModStore(context).showUnavailableArtwork());
        activity.finish();
    }
    private MainActivity browser(){
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("Recomps");return activity;
    }
    @Test public void carouselShowsOnlyArtworkWithTheSelectedTitleCenteredAbove() throws Exception {
        MainActivity activity=browser();
        View root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        HorizontalGameShelf shelf=root.findViewWithTag("recompShelf");
        TextView title=root.findViewWithTag("recompSelectedTitle");assertNotNull(title);
        assertEquals(Gravity.CENTER,title.getGravity());assertNull(title.getEllipsize());
        String original=title.getText().toString();
        ViewGroup card=(ViewGroup)shelf.findViewHolderForAdapterPosition(0).itemView;
        assertEquals("A recomp tile contains nothing except its cover",1,card.getChildCount());
        assertTrue(card.getChildAt(0) instanceof CoverView);
        int[] artPosition=new int[2],titlePosition=new int[2];
        card.getLocationOnScreen(artPosition);title.getLocationOnScreen(titlePosition);
        assertTrue(titlePosition[1]+title.getHeight()<=artPosition[1]);
        shelf.focusIndex(1);layout(root,1920,1080);
        assertNotEquals(original,title.getText().toString());
        View next=shelf.findViewHolderForAdapterPosition(1).itemView;
        assertTrue(next.getContentDescription().toString().startsWith(title.getText().toString()+","));
        String selected=title.getText().toString();
        activity.navigate("Home");activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);layout(root,1920,1080);
        title=root.findViewWithTag("recompSelectedTitle");assertEquals(original,title.getText().toString());
        String name="The Legend of Zelda: Ocarina of Time — Master Quest and the Original Adventure";
        title.setText(name);layout(root,822,1782);assertEquals(name,title.getText().toString());
        assertEquals(Integer.MAX_VALUE,title.getMaxLines());
        for(int i=0;i<title.getLineCount();i++)assertEquals(0,title.getLayout().getEllipsisCount(i));
        activity.finish();
    }
    private View findCard(View view){
        if(view.getId()==android.R.id.content){
            android.util.DisplayMetrics metrics=context.getResources().getDisplayMetrics();
            for(int pass=0;pass<2;pass++){layout(view,metrics.widthPixels,metrics.heightPixels);Shadows.shadowOf(Looper.getMainLooper()).idle();}
        }
        if(view.getTag() instanceof String&&view.getTag().toString().startsWith("recomp:")&&view.isClickable())return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View card=findCard(((ViewGroup)view).getChildAt(i));if(card!=null)return card;
        }
        return null;
    }
    private boolean hasText(View view,String text){
        if(view instanceof TextView&&((TextView)view).getText().toString().contains(text))return true;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)
            if(hasText(((ViewGroup)view).getChildAt(i),text))return true;
        return false;
    }
    private void render(MainActivity activity,String name,int width,int height) throws Exception {
        render(activity.findViewById(android.R.id.content),name,width,height);
    }
    private void render(View root,String name,int width,int height) throws Exception {
        layout(root,width,height);
        // Artwork is asynchronous; drain completed cache decodes without waiting on network.
        Thread.sleep(200);Shadows.shadowOf(Looper.getMainLooper()).idle();layout(root,width,height);
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);root.draw(new Canvas(bitmap));
        assertTrue(bitmap.getWidth()>0);
        if(output!=null)try(OutputStream out=new FileOutputStream(new File(output,name+".png"))){
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        bitmap.recycle();
    }
    private static void layout(View root,int width,int height){
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
    }
    private View findDescription(View view,String description){
        if(description.equals(view.getContentDescription()))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View match=findDescription(((ViewGroup)view).getChildAt(i),description);if(match!=null)return match;
        }
        return null;
    }
    private void findImages(View view,List<ImageView> images){
        if(view instanceof ImageView)images.add((ImageView)view);
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)findImages(((ViewGroup)view).getChildAt(i),images);
    }
    private TextView findText(View view,String text){
        if(view instanceof TextView&&((TextView)view).getText().toString().equals(text))return (TextView)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            TextView found=findText(((ViewGroup)view).getChildAt(i),text);if(found!=null)return found;
        }
        return null;
    }
}
