package app.modport;

import android.content.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.io.File;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w960dp-h540dp-land-xhdpi")
public class RecompBrowseTest {
    private static final String[] ARM={"arm64-v8a"};
    Context context;
    ModStore store;
    @Before public void setup() throws Exception {
        context=RuntimeEnvironment.getApplication();
        context.getSharedPreferences("recomp_browser",0).edit().clear().commit();
        new File(context.getFilesDir(),"modport.json").delete();
        new File(context.getFilesDir(),"modport.json.bak").delete();
        store=new ModStore(context);
        store.state.put("catalogVersion",1).put("startPage","Recomps");store.save();
        // These sorting/build fixtures intentionally have no registered artwork.
        store.state.put("showUnavailableArtwork",true);
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class,"SUPPORTED_ABIS",ARM);
    }
    JSONObject entry(String name,long downloads) throws Exception {
        return new JSONObject().put("id",name).put("name",name).put("repo","author/"+name.replace(" ",""))
                .put("platform","Nintendo 64").put("type","recomp").put("downloads",downloads)
                .put("rating",-1).put("ratingCount",0).put("publishedAt","2026-01-01T00:00:00Z")
                .put("art",new JSONObject()).put("requirements",new JSONObject()
                        .put("min_sdk",26).put("abi",new JSONArray().put("arm64-v8a")));
    }
    List<JSONObject> select(JSONArray entries,String sort){
        return RecompBrowse.select(entries,"","All platforms","All types","All builds",sort,35,ARM);
    }
    @Test public void popularitySortsTheWholeCatalogBeforeAnyPageLimit() throws Exception {
        JSONArray entries=new JSONArray();
        for(int i=1;i<=61;i++)entries.put(entry("Game "+i,i));
        List<JSONObject> ordered=select(entries,"Most downloaded");
        assertEquals(61,ordered.size());assertEquals("Game 61",ordered.get(0).getString("name"));
        assertEquals(22,ordered.get(39).getLong("downloads"));
    }
    @Test public void zeroDownloadsAreKnownAndMissingCountsSortLast() throws Exception {
        List<JSONObject> ordered=select(new JSONArray().put(entry("Unknown",-1)).put(entry("Zero",0)).put(entry("Popular",900)),
                "Most downloaded");
        assertEquals("Popular",ordered.get(0).getString("name"));assertEquals("Zero",ordered.get(1).getString("name"));
        assertEquals("Unknown",ordered.get(2).getString("name"));
        assertEquals("0 downloads",RecompBrowse.stats(ordered.get(1),"Most downloaded"));
        assertEquals("Download count unavailable",RecompBrowse.stats(ordered.get(2),"Most downloaded"));
    }
    @Test public void highestRatedUsesAverageThenVoteCountAndLeavesUnratedLast() throws Exception {
        JSONObject a=entry("A",100).put("rating",4.5).put("ratingCount",10);
        JSONObject b=entry("B",0).put("rating",5).put("ratingCount",1);
        JSONObject c=entry("C",1).put("rating",4.5).put("ratingCount",30);
        List<JSONObject> ordered=select(new JSONArray().put(a).put(entry("Unrated",9000)).put(b).put(c),"Highest rated");
        assertEquals("B",ordered.get(0).getString("name"));assertEquals("C",ordered.get(1).getString("name"));
        assertEquals("Unrated",ordered.get(3).getString("name"));
        assertTrue(RecompBrowse.stats(b,"Highest rated").contains("1 rating"));
    }
    @Test public void datesSortChronologicallyAndInvalidDatesAreLast() throws Exception {
        JSONObject old=entry("Old",1).put("publishedAt","2020-01-01T00:00:00Z");
        JSONObject recent=entry("Recent",1).put("publishedAt","2026-01-01T01:00:00+01:00");
        JSONObject unknown=entry("Unknown",1).put("publishedAt","not a date");
        List<JSONObject> ordered=select(new JSONArray().put(unknown).put(old).put(recent),"Recently updated");
        assertEquals("Recent",ordered.get(0).getString("name"));assertEquals("Unknown",ordered.get(2).getString("name"));
    }
    @Test public void alphabeticalSortIsCaseInsensitiveAndDeterministic() throws Exception {
        List<JSONObject> ordered=select(new JSONArray().put(entry("zebra",1)).put(entry("Beta",1)).put(entry("alpha",1)),"Name A–Z");
        assertEquals("alpha",ordered.get(0).getString("name"));assertEquals("zebra",ordered.get(2).getString("name"));
    }
    @Test public void compatibilitySeparatesKnownMatchesMissingDataAndFailures() throws Exception {
        JSONObject known=entry("Known",1),unknown=entry("Unknown",1).put("requirements",new JSONObject());
        JSONObject partial=entry("Partial",1).put("requirements",new JSONObject().put("min_sdk",26));
        JSONObject sdk=entry("SDK",1);sdk.getJSONObject("requirements").put("min_sdk",99);
        JSONObject cpu=entry("CPU",1);cpu.getJSONObject("requirements").put("abi",new JSONArray().put("x86_64"));
        assertEquals("Meets requirements",RecompBrowse.compatibility(known,35,ARM));
        assertEquals("Unknown requirements",RecompBrowse.compatibility(unknown,35,ARM));
        assertEquals("Unknown requirements",RecompBrowse.compatibility(partial,35,ARM));
        assertEquals("Not compatible",RecompBrowse.compatibility(sdk,35,ARM));
        assertEquals("Not compatible",RecompBrowse.compatibility(cpu,35,ARM));
        List<JSONObject> ordered=select(new JSONArray().put(cpu).put(unknown).put(known),"Compatible first");
        assertSame(known,ordered.get(0));assertSame(unknown,ordered.get(1));assertSame(cpu,ordered.get(2));
    }
    @Test public void searchPlatformTypeRequirementsAndSortCombine() throws Exception {
        JSONObject wanted=entry("Zelda",20),wrongPlatform=entry("Zelda Other",100).put("platform","PC");
        JSONObject wrongType=entry("Zelda Source",100).put("type","source-port");
        JSONObject unknown=entry("Zelda Unknown",900).put("requirements",new JSONObject());
        List<JSONObject> matches=RecompBrowse.select(new JSONArray().put(wrongPlatform).put(wanted).put(wrongType).put(unknown),
                "  ZELDA ","Nintendo 64","recomp","Meets requirements","Most downloaded",35,ARM);
        assertEquals(1,matches.size());assertSame(wanted,matches.get(0));
    }
    JSONObject rawCatalog() throws Exception {
        JSONObject asset=new JSONObject().put("name","game.apk").put("url","https://github.com/author/game/releases/download/v1/game.apk")
                .put("sha256","a".repeat(64));
        JSONObject fork=new JSONObject().put("repo","author/game").put("release",new JSONObject().put("tag","v1").put("asset",asset));
        return new JSONObject().put("schema_version",1).put("ports",new JSONArray().put(new JSONObject()
                .put("id","game").put("name","Game").put("forks",new JSONArray().put(fork))));
    }
    @Test public void parserPreservesRealForkDownloadAndRatingMetrics() throws Exception {
        JSONObject raw=rawCatalog(),port=raw.getJSONArray("ports").getJSONObject(0);
        port.getJSONArray("forks").getJSONObject(0).put("downloads",1234).put("rating",new JSONObject().put("n",13).put("avg",4.7));
        JSONObject result=RecompCatalog.parse(raw.toString()).getJSONObject(0);
        assertEquals(1234,result.getLong("downloads"));assertEquals(4.7,result.getDouble("rating"),0.001);
        assertEquals(13,result.getInt("ratingCount"));
    }
    @Test public void aggregatePopularityIsNotAttributedToEachSiblingFork() throws Exception {
        JSONObject raw=rawCatalog(),port=raw.getJSONArray("ports").getJSONObject(0);
        port.put("downloads",99000).put("rating",new JSONObject().put("n",99).put("avg",5));
        JSONObject other=new JSONObject(port.getJSONArray("forks").getJSONObject(0).toString()).put("repo","author/other");
        other.getJSONObject("release").getJSONObject("asset").put("url","https://github.com/author/other/releases/download/v1/game.apk");
        port.getJSONArray("forks").put(other);
        JSONArray results=RecompCatalog.parse(raw.toString());
        assertEquals(-1,results.getJSONObject(0).getLong("downloads"));
        assertEquals(-1,results.getJSONObject(1).getLong("downloads"));assertEquals(0,results.getJSONObject(1).getInt("ratingCount"));
    }
    @Test public void invalidRatingsStayUnknownRatherThanBecomingFakeScores() throws Exception {
        JSONObject raw=rawCatalog();
        raw.getJSONArray("ports").getJSONObject(0).getJSONArray("forks").getJSONObject(0)
                .put("rating",new JSONObject().put("n",9).put("avg","NaN"));
        JSONObject result=RecompCatalog.parse(raw.toString()).getJSONObject(0);
        assertEquals(-1,result.getDouble("rating"),0);assertEquals(0,result.getInt("ratingCount"));
    }
    @Test public void nativeControlsKeepSortAndTaskFiltersButResetOnlyFilters() throws Exception {
        JSONArray entries=new JSONArray();for(int i=1;i<=61;i++)entries.put(entry("Game "+i,i));
        store.state.put("recomps",entries);store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Recomps");
        View root=activity.findViewById(android.R.id.content);
        assertEquals("Recomps",activity.currentTab());
        chooseSort(root,"Most downloaded");idle(root);
        assertTrue(cards(root).get(0).getContentDescription().toString().startsWith("Game 61,"));
        findDescription(root,"Search").performClick();
        EditText search=findSearch(root);assertTrue(search.isShown());search.setText("Game 61");idle(root);assertEquals(1,cards(root).size());
        activity.navigate("Home");activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);idle(root);
        assertEquals("Game 61",findSearch(root).getText().toString());
        assertEquals("Most downloaded",context.getSharedPreferences("recomp_browser",0).getString("sort",""));
        findText(root,"Reset").performClick();idle(root);
        assertEquals("",findSearch(root).getText().toString());
        assertEquals("Most downloaded",context.getSharedPreferences("recomp_browser",0).getString("sort",""));
        assertEquals(61,((HorizontalGameShelf)root.findViewWithTag("recompShelf")).itemCount());assertTrue(cards(root).size()<20);
        chooseSort(root,"Highest rated");idle(root);
        assertEquals("Highest rated",context.getSharedPreferences("recomp_browser",0).getString("sort",""));
        activity.finish();
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();assertEquals("Home",activity.currentTab());
        activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);idle(root);
        assertEquals("",findSearch(root).getText().toString());assertEquals(61,((HorizontalGameShelf)root.findViewWithTag("recompShelf")).itemCount());
        findDescription(root,"Search").performClick();findText(root,"Reset").performClick();idle(root);
        assertEquals("Highest rated",context.getSharedPreferences("recomp_browser",0).getString("sort",""));activity.finish();
    }
    @Test public void nativeChooserRemainsReadableInLightModeAndOffersAllSorts() throws Exception {
        store.state.put("appearance","light").put("recomps",new JSONArray().put(entry("Game",100)));store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();activity.navigate("Settings");
        View root=activity.findViewById(android.R.id.content);idle(root);
        Spinner sort=findSpinner(root,"Appearance");assertNotNull(sort);
        TextView choice=(TextView)sort.getAdapter().getDropDownView(0,null,new LinearLayout(activity));
        assertEquals(MainActivity.WHITE,choice.getCurrentTextColor());
        assertTrue(Color.luminance(((android.graphics.drawable.ColorDrawable)choice.getBackground().getCurrent()).getColor())<0.1);
        assertNotNull(sort.getOnFocusChangeListener());
        activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);
        findDescription(root,"Sort and filters").performClick();
        android.app.AlertDialog filters=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        filters.getListView().performItemClick(null,2,2);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);assertTrue(dialog.isShowing());assertEquals(5,dialog.getListView().getCount());
        dialog.dismiss();activity.finish();
    }
    private void idle(View root){
        root.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));
        root.layout(0,0,1920,1080);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }
    @Test public void groupedDetailsSwitchEveryBuildFieldAndFavoritesPersist() throws Exception {
        JSONObject first=entry("Zelda",10).put("gameId","zelda").put("id","zelda#first")
                .put("repo","author/first").put("version","v1").put("description","First build description")
                .put("assets",new JSONArray().put(new JSONObject().put("label","First files").put("instructions_md","First instructions")));
        JSONObject second=entry("Zelda",20).put("gameId","zelda").put("id","zelda#second")
                .put("repo","other/second").put("version","v2").put("description","Second build description")
                .put("assets",new JSONArray().put(new JSONObject().put("label","Second files").put("instructions_md","Second instructions")));
        second.getJSONObject("requirements").put("min_sdk",99);
        store.state.put("recomps",new JSONArray().put(first).put(second).put(entry("Other",1)));store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("Recomps");
        View root=activity.findViewById(android.R.id.content);idle(root);assertEquals(2,cards(root).size());
        View game=null;for(View card:cards(root))if(card.getContentDescription().toString().startsWith("Zelda,"))game=card;
        assertNotNull(game);game.performClick();
        android.app.Dialog details=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View page=details.getWindow().getDecorView();idle(page);
        assertTrue(allText(page).contains("First files"));
        findDescription(page,"Toggle favorite").performClick();
        assertTrue(context.getSharedPreferences("recomp_browser",0).getStringSet("favorites",Collections.emptySet()).contains("zelda"));
        findDescriptionPrefix(page,"Select build.").performClick();
        android.app.AlertDialog builds=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();builds.getListView().performItemClick(null,1,1);idle(page);
        assertTrue(allText(page).contains("Second files"));assertFalse(allText(page).contains("First files"));
        assertNotNull(findText(page,"Second build description"));assertTrue(allText(page).contains("other/second"));
        assertTrue(allText(page).contains("99"));details.dismiss();
        findDescriptionPrefix(root,"Favorites").performClick();idle(root);assertEquals(1,cards(root).size());
        activity.navigate("Home");activity.navigate("Recomps");root=activity.findViewById(android.R.id.content);idle(root);
        assertEquals(1,cards(root).size());
        assertTrue(cards(root).get(0).getContentDescription().toString().startsWith("Zelda,"));
        activity.finish();
    }
    private View findDescriptionPrefix(View view,String prefix){
        if(view.getContentDescription()!=null&&view.getContentDescription().toString().startsWith(prefix))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View found=findDescriptionPrefix(((ViewGroup)view).getChildAt(i),prefix);if(found!=null)return found;
        }
        return null;
    }
    private String allText(View view){
        StringBuilder result=new StringBuilder();
        if(view instanceof TextView)result.append(((TextView)view).getText()).append('\n');
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)result.append(allText(((ViewGroup)view).getChildAt(i)));
        return result.toString();
    }
    private void chooseSort(View root,String choice){
        findDescription(root,"Sort and filters").performClick();
        android.app.AlertDialog filters=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        filters.getListView().performItemClick(null,2,2);
        android.app.AlertDialog choices=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        int index=Arrays.asList(RecompBrowse.SORTS).indexOf(choice);
        choices.getListView().performItemClick(null,index,index);
    }
    private View findDescription(View view,String description){
        if(description.equals(view.getContentDescription()))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View found=findDescription(((ViewGroup)view).getChildAt(i),description);if(found!=null)return found;
        }
        return null;
    }
    private Spinner findSpinner(View view,String purpose){
        if(view instanceof Spinner&&((Spinner)view).getPrompt()!=null&&((Spinner)view).getPrompt().toString().startsWith(purpose))return (Spinner)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){Spinner found=findSpinner(((ViewGroup)view).getChildAt(i),purpose);if(found!=null)return found;}
        return null;
    }
    private EditText findSearch(View view){
        if(view instanceof EditText)return (EditText)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){EditText found=findSearch(((ViewGroup)view).getChildAt(i));if(found!=null)return found;}
        return null;
    }
    private TextView findText(View view,String text){
        if(view instanceof TextView&&text.equals(((TextView)view).getText().toString()))return (TextView)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){TextView found=findText(((ViewGroup)view).getChildAt(i),text);if(found!=null)return found;}
        return null;
    }
    private List<View> cards(View view){
        List<View> result=new ArrayList<>();
        if(view.getTag() instanceof String&&view.getTag().toString().startsWith("recomp:")&&view.isClickable())result.add(view);
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)result.addAll(cards(((ViewGroup)view).getChildAt(i)));
        return result;
    }
}
