package app.modport;

import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class RecompLibraryTest {
    final long now=Instant.parse("2026-11-29T00:00:00Z").toEpochMilli();
    RecompLibrary.Options options;
    @Before public void setup(){options=new RecompLibrary.Options();}
    JSONObject build(String game,String repo,long downloads) throws Exception {
        return new JSONObject().put("id",game+"#"+repo).put("gameId",game).put("name",game)
                .put("repo",repo).put("package",repo.replace('/','.')).put("downloads",downloads)
                .put("platform","Nintendo 64").put("type","recomp").put("addedAt","2026-11-26T00:00:00Z")
                .put("requirements",new JSONObject().put("min_sdk",26).put("abi",new JSONArray().put("arm64-v8a")));
    }
    List<RecompLibrary.Game> select(JSONArray entries,Set<String> favorites,Set<String> packages){
        return RecompLibrary.select(entries,options,favorites,packages,now,35,new String[]{"arm64-v8a"});
    }
    @Test public void gameHasOneCardButKeepsAllItsBuilds() throws Exception {
        JSONArray entries=new JSONArray().put(build("Zelda","author/build",100)).put(build("Zelda","other/build",200));
        options.sort="Most downloaded";
        List<RecompLibrary.Game> games=select(entries,Collections.emptySet(),Collections.emptySet());
        assertEquals(1,games.size());assertEquals(2,games.get(0).builds.size());
        assertEquals("other/build",games.get(0).entry.getString("repo"));
    }
    @Test public void filteredResultsStillOfferOtherBuildsInDetails() throws Exception {
        JSONObject supported=build("Zelda","author/build",100),unsupported=build("Zelda","other/build",999);
        unsupported.getJSONObject("requirements").put("min_sdk",99);
        options.compatibility="Meets requirements";
        RecompLibrary.Game game=select(new JSONArray().put(unsupported).put(supported),Collections.emptySet(),Collections.emptySet()).get(0);
        assertSame(supported,game.entry);assertEquals(2,game.builds.size());
    }
    @Test public void compatibleTabDoesNotTreatMissingRequirementsAsCompatible() throws Exception {
        JSONObject unknown=build("Unknown","author/unknown",1).put("requirements",new JSONObject());
        options.status="Compatible";
        List<RecompLibrary.Game> games=select(new JSONArray().put(unknown).put(build("Known","author/known",2)),Collections.emptySet(),Collections.emptySet());
        assertEquals(1,games.size());assertEquals("Known",games.get(0).name);
    }
    @Test public void compatibleTabFindsMatchingSiblingEvenWhenFirstBuildFails() throws Exception {
        JSONObject unsupported=build("Zelda","author/old",99),supported=build("Zelda","other/current",1);
        unsupported.getJSONObject("requirements").put("min_sdk",99);
        options.sort="Most downloaded";options.status="Compatible";
        List<RecompLibrary.Game> games=select(new JSONArray().put(unsupported).put(supported),Collections.emptySet(),Collections.emptySet());
        assertEquals(1,games.size());assertSame(supported,games.get(0).entry);
    }
    @Test public void installedViewRecognizesAnyBuildWithoutChangingDownloadReceipts() throws Exception {
        JSONObject a=build("Zelda","author/first",100),b=build("Zelda","other/second",1);
        options.status="Installed";
        List<RecompLibrary.Game> games=select(new JSONArray().put(a).put(b).put(build("Other","author/absent",5)),
                Collections.emptySet(),Collections.singleton("other.second"));
        assertEquals(1,games.size());assertTrue(RecompLibrary.installed(games.get(0),Collections.singleton("other.second")));
        assertEquals(2,games.get(0).builds.size());
    }
    @Test public void favoriteIdentitySurvivesNewCatalogBuildsAndOldCacheFormat() throws Exception {
        JSONObject a=build("Zelda","author/first",10),b=build("Zelda","author/second",20);a.remove("gameId");
        assertEquals("Zelda",RecompLibrary.key(a));options.status="Favorites";
        List<RecompLibrary.Game> games=select(new JSONArray().put(a).put(b).put(build("Other","author/other",100)),
                Collections.singleton("Zelda"),Collections.emptySet());
        assertEquals(1,games.size());assertEquals(2,games.get(0).builds.size());
    }
    @Test public void newTabUsesAdditionDateNotJustANewRelease() throws Exception {
        JSONObject old=build("Old","author/old",1).put("addedAt","2026-10-01T00:00:00Z")
                .put("publishedAt","2026-11-28T00:00:00Z");
        JSONObject fresh=build("New","author/new",2);
        JSONObject missing=build("Unknown","author/unknown",3);missing.remove("addedAt");
        options.status="New";
        List<RecompLibrary.Game> games=select(new JSONArray().put(old).put(fresh).put(missing),Collections.emptySet(),Collections.emptySet());
        assertEquals(1,games.size());assertEquals("New",games.get(0).name);
        assertFalse(RecompLibrary.isNew(fresh.put("addedAt","2027-01-01T00:00:00Z"),now));
    }
    @Test public void statusSearchAndPlatformFiltersCombineBeforeGrouping() throws Exception {
        options.query="zelda";options.status="Favorites";options.platform="PC";
        JSONObject wanted=build("Zelda","author/pc",1).put("platform","PC");
        List<RecompLibrary.Game> games=select(new JSONArray().put(build("Zelda","author/n64",5)).put(wanted),
                Collections.singleton("Zelda"),Collections.emptySet());
        assertEquals(1,games.size());assertSame(wanted,games.get(0).entry);assertEquals(2,games.get(0).builds.size());
    }
}
