package app.modport;

import android.content.Context;
import android.os.Build;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class CatalogSourcesTest {
    static final String HASH="a".repeat(64);
    @Before public void setup(){
        org.robolectric.util.ReflectionHelpers.setStaticField(Build.class,"SUPPORTED_ABIS",new String[]{"arm64-v8a","armeabi-v7a"});
    }
    JSONObject build(String id,String name,String platform,String repo) throws Exception {
        return CatalogAdapters.entry("openports",id,name,platform,repo,"https://openportsgames.com/en/ports/"+id+"/")
                .put("url","https://github.com/"+repo+"/releases/download/v1/game.apk").put("sha256",HASH).put("version","v1");
    }
    @Test public void repeatedGamesShareOneCardButDifferentEditionsAndAuthorsSurvive() throws Exception {
        JSONObject original=build("soh","The Legend of Zelda: Ocarina of Time","Nintendo 64","Waterdish/Shipwright-Android");
        JSONObject same=build("ocarina-of-time","The Legend of Zelda: Ocarina of Time","N64","waterdish/Shipwright-Android");
        JSONObject alternate=build("other-oot","The Legend of Zelda: Ocarina of Time","N64","another/oot").put("sha256","b".repeat(64));
        JSONObject remake=build("oot3d","The Legend of Zelda: Ocarina of Time","3DS","author/oot3d");
        JSONArray primary=new JSONArray().put(original);
        CatalogMerge.Result result=CatalogMerge.combine(Arrays.asList(primary,new JSONArray().put(same).put(alternate).put(remake)),primary);
        assertEquals(3,result.entries.length());assertEquals("soh",result.aliases.get("ocarina-of-time"));
        Set<String> games=new HashSet<>();for(int i=0;i<result.entries.length();i++)games.add(RecompLibrary.key(result.entries.getJSONObject(i)));
        assertEquals(2,games.size());assertEquals(1,result.duplicates);
        assertTrue(CatalogMerge.downloadable(result.entries.getJSONObject(0)));
    }
    @Test public void sourceReferencesDoNotBecomeFakeAlternativeBuilds() throws Exception {
        JSONObject checked=build("black-android","BLACK","Xbox","author/black");
        JSONObject guide=CatalogAdapters.entry("droidports","black","Black","Xbox","","https://droidports.com/games/black/");
        CatalogMerge.Result result=CatalogMerge.combine(Arrays.asList(new JSONArray().put(checked),new JSONArray().put(guide)),new JSONArray().put(checked));
        assertEquals(1,result.entries.length());assertEquals(2,result.entries.getJSONObject(0).getJSONArray("catalogs").length());
        assertEquals(HASH,result.entries.getJSONObject(0).getString("sha256"));
    }
    @Test public void refreshingDirectoriesRetainsPreviouslyResolvedAndCheckedReleases() throws Exception {
        JSONObject directory=CatalogAdapters.entry("droidports","game","Game","PC","","https://droidports.com/games/game/");
        JSONObject resolved=new JSONObject(directory.toString()).put("repo","author/game")
                .put("url","https://github.com/author/game/releases/download/v1/game.apk").put("sha256",HASH).put("version","v1");
        CatalogMerge.Result result=CatalogMerge.combine(Collections.singletonList(new JSONArray().put(directory)),new JSONArray().put(resolved));
        assertTrue(CatalogMerge.downloadable(result.entries.getJSONObject(0)));assertEquals("v1",result.entries.getJSONObject(0).getString("version"));
    }
    @Test public void matchingProjectsCannotOverwriteVerifiedApksWithOldDirectoryHints() throws Exception {
        JSONObject checked=build("game","Game","PC","author/game");
        JSONObject directory=CatalogAdapters.entry("openports","game-new-name","Game","Windows","AUTHOR/GAME","https://openportsgames.com/en/ports/game/");
        directory.put("version","ancient");
        CatalogMerge.Result result=CatalogMerge.combine(Arrays.asList(new JSONArray().put(checked),new JSONArray().put(directory)),new JSONArray().put(checked));
        assertEquals(1,result.entries.length());assertEquals("v1",result.entries.getJSONObject(0).getString("version"));
    }
    @Test public void platformAndTitleAliasesDoNotRemoveRemakeIdentity() {
        assertEquals(CatalogMerge.titleKey("Forza Horizon"),CatalogMerge.titleKey("Forza Horizon (2012)"));
        assertEquals("gamecube",CatalogMerge.platform("Nintendo GameCube"));
        assertNotEquals(CatalogMerge.titleKey("Resident Evil 4"),CatalogMerge.titleKey("Resident Evil 4 Remake"));
        assertEquals("thexder",CatalogMerge.titleKey("Thexder"));
        assertNotEquals(CatalogMerge.titleKey("Prey (2006)"),CatalogMerge.titleKey("Prey (2017)"));
    }
    @Test public void collidingDirectoryIdsCannotMergeDifferentPlatformsOrGames() throws Exception {
        JSONObject one=CatalogAdapters.entry("openports","same-id","Original","N64","author/one","https://openportsgames.com/en/ports/one/");
        JSONObject two=CatalogAdapters.entry("droidports","same-id","Different game","Xbox","author/two","https://droidports.com/games/two/");
        CatalogMerge.Result result=CatalogMerge.combine(Arrays.asList(new JSONArray().put(one),new JSONArray().put(two)),new JSONArray());
        assertEquals(2,result.entries.length());assertNotEquals(RecompLibrary.key(result.entries.getJSONObject(0)),RecompLibrary.key(result.entries.getJSONObject(1)));
    }
    @Test public void refreshPreservesDownloadsRomRootsAndDashboardChoices() throws Exception {
        Context context=RuntimeEnvironment.getApplication();ModStore store=new ModStore(context);
        store.recompDownloads().put(new JSONObject().put("id","keep-download").put("name","Keep").put("sha256",HASH));
        store.romRoots().put(new JSONObject().put("id","keep-root").put("uri","content://provider/tree/keep").put("roms",new JSONArray()));
        store.dashboard().put("games",false);store.save();
        JSONObject entry=build("one","One","N64","author/one");CatalogMerge.Result merged=CatalogMerge.combine(Collections.singletonList(new JSONArray().put(entry)),store.recomps());
        CatalogSources.apply(store,new CatalogSources.Update(merged,new JSONObject(),new JSONObject(),""));
        ModStore reopened=new ModStore(context);
        assertEquals("keep-download",reopened.recompDownloads().getJSONObject(0).getString("id"));
        assertEquals("keep-root",reopened.romRoots().getJSONObject(0).getString("id"));assertFalse(reopened.featureVisible("games"));
        assertEquals(1,reopened.state.getInt("catalogVersion"));
    }
    @Test public void droidPortsParsesEmbeddedDataWithoutExecutingScripts() throws Exception {
        String html="<script>alert('never run');</script><script type='application/json' id='catalog-data'>"+
                "[{\"id\":\"black\",\"title\":\"BLACK\",\"platform\":\"Xbox\",\"type\":\"recompilation\",\"description\":\"Xbox port\"}]</script>";
        JSONArray entries=CatalogAdapters.droidPorts(html);assertEquals(1,entries.length());
        assertEquals("xbox",entries.getJSONObject(0).getString("platformId"));
        assertFalse(CatalogMerge.downloadable(entries.getJSONObject(0)));
    }
    @Test public void openPortsImportsAndroidGamesAndEnglishFieldsOnly() throws Exception {
        JSONObject android=new JSONObject().put("id","one").put("game","Game One").put("title","Juego para Android")
                .put("kind","game").put("platforms",new JSONArray().put("android")).put("summary","English summary")
                .put("summaryEs","Texto en español").put("originalSystems",new JSONArray().put("Nintendo 64"))
                .put("sources",new JSONArray().put("https://github.com/author/game"));
        JSONObject pc=new JSONObject(android.toString()).put("platforms",new JSONArray().put("windows"));
        JSONObject tool=new JSONObject(android.toString()).put("kind","tool");
        JSONArray entries=CatalogAdapters.openPorts(new JSONObject().put("schema","openportsgames/catalog").put("version",2)
                .put("ports",new JSONArray().put(android).put(pc).put(tool)).toString());
        assertEquals(1,entries.length());JSONObject entry=entries.getJSONObject(0);
        assertEquals("Game One",entry.getString("name"));assertEquals("English summary",entry.getString("description"));
        assertEquals("author/game",entry.getString("repo"));assertFalse(entry.toString().contains("español"));
    }
    @Test public void releaseResolutionRequiresAPublishedChecksumAndCorrectAuthor() throws Exception {
        JSONObject listing=CatalogAdapters.entry("openports","game","Game","PC","author/game","https://openportsgames.com/en/ports/game/");
        JSONObject asset=new JSONObject().put("name","game-arm64.apk").put("browser_download_url","https://github.com/author/game/releases/download/v2/game.apk")
                .put("digest","sha256:"+HASH).put("size",123).put("download_count",32);
        JSONArray releases=new JSONArray().put(new JSONObject().put("tag_name","v2").put("assets",new JSONArray().put(asset)));
        JSONObject resolved=ReleaseDiscovery.select(listing,"author/game",releases,url->"");
        assertEquals(HASH,resolved.getString("sha256"));assertEquals(32,resolved.getInt("downloads"));assertTrue(CatalogMerge.downloadable(resolved));
        asset.remove("digest");
        try{ReleaseDiscovery.select(listing,"author/game",releases,url->"");fail("Missing hashes must not become installable");}catch(IOException expected){}
        asset.put("digest","sha256:"+HASH).put("browser_download_url","https://github.com/impostor/game/releases/download/v2/game.apk");
        try{ReleaseDiscovery.select(listing,"author/game",releases,url->"");fail("Wrong authors must be rejected");}catch(IOException expected){}
    }
    @Test public void checksumFilesAreBoundToTheSelectedFilename() throws Exception {
        JSONObject listing=CatalogAdapters.entry("openports","game","Game","PC","author/game","https://openportsgames.com/en/ports/game/");
        JSONArray assets=new JSONArray().put(new JSONObject().put("name","game-arm64.apk").put("browser_download_url","https://github.com/author/game/releases/download/v2/game-arm64.apk"))
                .put(new JSONObject().put("name","SHA256SUMS").put("browser_download_url","https://github.com/author/game/releases/download/v2/SHA256SUMS"));
        JSONArray releases=new JSONArray().put(new JSONObject().put("tag_name","v2").put("assets",assets));
        assertEquals(HASH,ReleaseDiscovery.select(listing,"author/game",releases,url->HASH+"  game-arm64.apk\n").getString("sha256"));
        try{ReleaseDiscovery.select(listing,"author/game",releases,url->HASH+"  other.apk\n");fail("A sibling hash is not evidence");}catch(IOException expected){}
    }
    @Test public void actualPublicSourceFixturesParseAndMerge() throws Exception {
        File snapshot=new File(System.getProperty("modport.catalogFixture","/nonexistent"));
        File directory=new File(snapshot.getParentFile(),"source-review");
        Assume.assumeTrue(new File(directory,"openports-api").isFile());
        File current=new File(snapshot.getParentFile(),"recomp-index-current.json");if(current.isFile())snapshot=current;
        JSONArray primary=RecompCatalog.parse(read(snapshot));
        JSONArray open=CatalogAdapters.openPorts(read(new File(directory,"openports-api")));
        JSONArray droid=CatalogAdapters.droidPorts(read(new File(directory,"droidports.html")));
        JSONArray pages=CatalogAdapters.recompediaDirectory(read(new File(directory,"recompedia.html")));
        JSONArray oot=CatalogAdapters.recompediaGame(read(new File(directory,"recompedia-ocarina.html")),"https://recompedia.com/recomp/ocarina-of-time");
        assertTrue(open.length()>300);assertTrue(droid.length()>200);assertTrue(pages.length()>40);
        assertEquals("Waterdish/Shipwright-Android",oot.getJSONObject(0).getString("repo"));assertEquals("n64",oot.getJSONObject(0).getString("platformId"));
        JSONArray recompedia=oot;File manifest=new File(directory,"recompedia-pages/manifest.json");
        if(manifest.isFile()){
            recompedia=new JSONArray();JSONArray captured=new JSONArray(read(manifest));int parsed=0,authored=0;
            for(int i=0;i<captured.length();i++){
                JSONObject page=captured.getJSONObject(i);if(!page.optBoolean("ok"))continue;
                try{
                    JSONArray records=CatalogAdapters.recompediaGame(read(new File(manifest.getParentFile(),page.getString("file"))),page.getString("page"));
                    parsed++;for(int j=0;j<records.length();j++){JSONObject record=records.getJSONObject(j);recompedia.put(record);if(!record.optString("repo").isEmpty())authored++;}
                }catch(Exception customPage){
                    String url=page.getString("page");
                    recompedia.put(CatalogAdapters.entry("recompedia",url.substring(url.lastIndexOf('/')+1),page.getString("name"),"Other","",url));
                }
            }
            assertTrue("Most project pages must parse as structured Android listings",parsed>35);
            assertTrue("Project links must identify Android authors, not just guide pages",authored>20);
            System.out.println("Recompedia: "+parsed+" structured pages / "+captured.length()+" captured, "+authored+" Android author builds.");
        }
        CatalogMerge.Result result=CatalogMerge.combine(Arrays.asList(primary,open,droid,recompedia),primary);
        int covered=approvedGames(result.entries);
        assertTrue("Hundreds of reviewed English covers must survive import",covered>500);
        for(int round=0;round<3;round++){
            result=CatalogMerge.combine(Arrays.asList(primary,open,droid,recompedia),result.entries);
            assertTrue("Repeated refresh must not erase reviewed artwork identities",approvedGames(result.entries)>=covered);
        }
        assertTrue(result.duplicates>100);Files.write(new File(directory,"merged-preview.json").toPath(),result.entries.toString().getBytes("UTF-8"));
        Set<String> titles=new HashSet<>();for(int i=0;i<result.entries.length();i++)titles.add(RecompLibrary.key(result.entries.getJSONObject(i)));
        System.out.println("Merged "+result.entries.length()+" builds / "+titles.size()+" games; rejected "+result.duplicates+" repeated builds.");
    }
    private static String read(File file) throws Exception{return new String(Files.readAllBytes(file.toPath()),"UTF-8");}
    private static int approvedGames(JSONArray entries) throws Exception{
        Set<String> games=new HashSet<>();
        for(int i=0;i<entries.length();i++){JSONObject e=entries.getJSONObject(i);if(!EnglishCatalog.artwork(e,"cover").isEmpty())games.add(RecompLibrary.key(e));}
        return games.size();
    }
    @Test public void temporaryArtworkFailuresDoNotPermanentlyHideTheCatalog() throws Exception{
        Context context=RuntimeEnvironment.getApplication();JSONObject game=new JSONObject().put("gameId","black-android").put("platformId","xbox");
        String url=Artwork.source(game,"cover");
        context.getSharedPreferences("artwork_health",0).edit().clear().putStringSet("failed",Collections.singleton(url)).commit();
        assertTrue("Legacy transient failures should retry after upgrading",Artwork.available(context,game));
        for(int code:new int[]{403,408,429,500,502,503})assertFalse(Artwork.permanentlyMissing(code));
        assertTrue(Artwork.permanentlyMissing(404));assertTrue(Artwork.permanentlyMissing(410));
        Artwork.outcome(context,url,false);assertFalse("Confirmed broken covers stay hidden",Artwork.available(context,game));
        Artwork.resetFailures(context);assertTrue(Artwork.available(context,game));
    }
    @Test public void romArtworkKeepsOriginalPlatformsAndEnglishBoxRegions() throws Exception{
        JSONObject n64=new JSONObject().put("name","Legend of Zelda, The - Ocarina of Time (USA).z64").put("system","Nintendo 64");
        assertTrue(RomArtwork.remote(n64).contains("Nintendo_-_Nintendo_64"));
        assertFalse(RomArtwork.remote(n64).contains("Switch"));
        JSONObject foreign=new JSONObject().put("name","Game (Spain).gba").put("system","Game Boy Advance");
        assertTrue(RomArtwork.remote(foreign).endsWith("Game%20%28USA%29.png"));assertFalse(RomArtwork.remote(foreign).contains("Spain"));
        JSONObject unknown=new JSONObject().put("name","Black.iso").put("system","Disc image / descriptor (system unconfirmed)");
        assertEquals("",RomArtwork.remote(unknown));unknown.put("path","Xbox/Black.iso");
        assertTrue(RomArtwork.remote(unknown).contains("Microsoft_-_Xbox"));
    }
}
