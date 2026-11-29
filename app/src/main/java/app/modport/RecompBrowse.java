package app.modport;

import org.json.*;
import java.text.NumberFormat;
import java.time.*;
import java.time.format.*;
import java.util.*;

/** Catalog filtering and ordering, independent of the native view or pagination. */
final class RecompBrowse {
    static final String[] SORTS={"Most downloaded","Highest rated","Recently updated","Name A–Z","Compatible first"};
    static final String[] COMPATIBILITY={"All builds","Meets requirements","Unknown requirements","Not compatible"};

    static List<JSONObject> select(JSONArray entries,String query,String platform,String type,
            String compatibility,String sort,int sdk,String[] abis) {
        ArrayList<JSONObject> matches=new ArrayList<>();
        String needle=query==null?"":query.trim().toLowerCase(Locale.ROOT);
        for(int i=0;i<entries.length();i++){
            JSONObject entry=entries.optJSONObject(i);if(entry==null)continue;
            if(!"All platforms".equals(platform)&&!platform.equals(entry.optString("platform")))continue;
            if(!"All types".equals(type)&&!type.equals(entry.optString("type")))continue;
            if(!"All builds".equals(compatibility)&&!compatibility.equals(compatibility(entry,sdk,abis)))continue;
            String hay=(entry.optString("name")+" "+entry.optString("portName")+" "+entry.optString("repo")+" "+
                    entry.optString("description")+" "+entry.optString("platform")+" "+entry.optString("type")).toLowerCase(Locale.ROOT);
            if(hay.contains(needle))matches.add(entry);
        }
        Comparator<JSONObject> order;
        switch(sort){
            case "Most downloaded": order=(a,b)->Long.compare(downloads(b),downloads(a));break;
            case "Highest rated": order=(a,b)->{
                int rating=Double.compare(rating(b),rating(a));
                return rating!=0?rating:Integer.compare(b.optInt("ratingCount"),a.optInt("ratingCount"));
            };break;
            case "Compatible first": order=(a,b)->Integer.compare(rank(a,sdk,abis),rank(b,sdk,abis));break;
            case "Name A–Z": order=(a,b)->0;break;
            default:
                Map<JSONObject,Long> dates=new IdentityHashMap<>();
                for(JSONObject entry:matches)dates.put(entry,published(entry));
                order=(a,b)->Long.compare(dates.get(b),dates.get(a));
        }
        Comparator<JSONObject> names=Comparator.comparing(e->e.optString("name"),String.CASE_INSENSITIVE_ORDER);
        matches.sort(order.thenComparing(names).thenComparing(e->e.optString("repo")).thenComparing(e->e.optString("id")));
        return matches;
    }
    static String compatibility(JSONObject entry,int sdk,String[] abis){
        if(!RecompCatalog.incompatibility(entry,sdk,abis).isEmpty())return "Not compatible";
        JSONObject requirements=entry.optJSONObject("requirements");
        JSONArray cpu=requirements==null?null:requirements.optJSONArray("abi");
        if(requirements==null||requirements.optInt("min_sdk")<=0||cpu==null||cpu.length()==0)return "Unknown requirements";
        return "Meets requirements";
    }
    private static int rank(JSONObject entry,int sdk,String[] abis){
        switch(compatibility(entry,sdk,abis)){
            case "Meets requirements":return 0;
            case "Unknown requirements":return 1;
            default:return 2;
        }
    }
    private static long downloads(JSONObject entry){return Math.max(-1,entry.optLong("downloads",-1));}
    private static double rating(JSONObject entry){
        double average=entry.optDouble("rating",-1);
        return entry.optInt("ratingCount")>0&&Double.isFinite(average)&&average>=0&&average<=5?average:-1;
    }
    private static long published(JSONObject entry){
        try{return Instant.parse(entry.optString("publishedAt")).toEpochMilli();}
        catch(RuntimeException invalid){return Long.MIN_VALUE;}
    }
    static String stats(JSONObject entry,String sort){
        NumberFormat number=NumberFormat.getIntegerInstance(Locale.US);
        if("Highest rated".equals(sort)){
            int count=entry.optInt("ratingCount");
            return rating(entry)<0?"Not rated":String.format(Locale.US,"%.1f / 5 · %s %s",
                    rating(entry),number.format(count),count==1?"rating":"ratings");
        }
        if("Recently updated".equals(sort)){
            long epoch=published(entry);
            return epoch==Long.MIN_VALUE?"Update date unavailable":"Updated "+Instant.ofEpochMilli(epoch)
                    .atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.US));
        }
        long count=downloads(entry);
        return count<0?("Most downloaded".equals(sort)?"Download count unavailable":""):
                number.format(count)+(count==1?" download":" downloads");
    }
}
