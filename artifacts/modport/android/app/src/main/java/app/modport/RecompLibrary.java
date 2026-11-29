package app.modport;

import org.json.*;
import java.time.Instant;
import java.util.*;

/** Game-level library state. Individual build records and installation receipts stay intact. */
final class RecompLibrary {
    static final String[] STATUSES={"All","New","Compatible","Installed","Favorites"};
    static final class Options {
        String query="",platform="All platforms",type="All types",compatibility="All builds",
                sort="Recently updated",status="All";
    }
    static final class Game {
        final String id,name;
        final List<JSONObject> builds;
        final JSONObject entry;
        Game(String id,List<JSONObject> builds,JSONObject entry){
            this.id=id;this.name=entry.optString("name");
            this.builds=Collections.unmodifiableList(new ArrayList<>(builds));this.entry=entry;
        }
    }
    static String key(JSONObject entry){
        String game=entry.optString("gameId");
        if(!game.isEmpty())return game;
        String id=entry.optString("id");
        if(id.contains("#"))return id.substring(0,id.indexOf('#'));
        return id.isEmpty()?entry.optString("name")+"#"+entry.optString("platform"):id;
    }
    static boolean installed(Game game,Set<String> packages){
        for(JSONObject build:game.builds)if(packages.contains(build.optString("package")))return true;
        return false;
    }
    static boolean isNew(JSONObject entry,long now){
        try{
            long added=Instant.parse(entry.optString("addedAt")).toEpochMilli();
            return added<=now&&added>=now-14L*24*60*60*1000;
        }catch(RuntimeException missing){return false;}
    }
    static List<Game> select(JSONArray entries,Options options,Set<String> favorites,Set<String> installed,
            long now,int sdk,String[] abis){
        Map<String,List<JSONObject>> builds=new LinkedHashMap<>();
        for(int i=0;i<entries.length();i++){
            JSONObject entry=entries.optJSONObject(i);if(entry==null)continue;
            builds.computeIfAbsent(key(entry),ignored->new ArrayList<>()).add(entry);
        }
        List<JSONObject> candidates=RecompBrowse.select(entries,options.query,options.platform,options.type,
                options.compatibility,options.sort,sdk,abis);
        List<Game> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(JSONObject entry:candidates){
            String id=key(entry);if(seen.contains(id))continue;
            Game game=new Game(id,builds.get(id),entry);
            if("Favorites".equals(options.status)&&!favorites.contains(id))continue;
            if("Installed".equals(options.status)&&!installed(game,installed))continue;
            if("Compatible".equals(options.status)&&
                    !"Meets requirements".equals(RecompBrowse.compatibility(entry,sdk,abis)))continue;
            if("New".equals(options.status)&&game.builds.stream().noneMatch(build->isNew(build,now)))continue;
            seen.add(id);result.add(game);
        }
        return result;
    }
}
