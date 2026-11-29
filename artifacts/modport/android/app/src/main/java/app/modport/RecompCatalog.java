package app.modport;

import org.json.*;
import java.io.*;
import java.net.URL;
import java.util.*;

/** Independent client for Recompa's public catalog schema; no Recompa app code is included. */
final class RecompCatalog {
    static final String URL="https://recompa.app/index.json";
    static JSONArray fetch() throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        ModRepository.transfer(URL,bytes,24L*1024*1024);
        return parse(bytes.toString("UTF-8"));
    }
    static JSONArray parse(String json) throws Exception {
        JSONObject index=new JSONObject(json);
        if(index.getInt("schema_version")!=1)throw new IOException("Unsupported Recompa catalog version.");
        JSONArray ports=index.getJSONArray("ports"),result=new JSONArray();
        if(ports.length()>5000)throw new IOException("Catalog is too large.");
        Map<String,String> platforms=new HashMap<>();
        JSONArray platformList=index.optJSONArray("platforms");
        if(platformList!=null)for(int i=0;i<platformList.length();i++) {
            JSONObject p=platformList.getJSONObject(i);platforms.put(p.optString("id"),p.optString("name"));
        }
        Set<String> seen=new HashSet<>();
        for(int i=0;i<ports.length();i++) {
            JSONObject port=ports.getJSONObject(i);
            if("recompa-app".equals(port.optString("id")))continue;
            JSONArray forks=port.optJSONArray("forks");
            if(forks==null)continue;
            for(int j=0;j<forks.length();j++) {
                JSONObject fork=forks.getJSONObject(j),release=fork.optJSONObject("release");
                if(release==null)continue;
                JSONObject asset=release.optJSONObject("asset");
                if(asset==null||!asset.optString("name").toLowerCase(Locale.ROOT).endsWith(".apk"))continue;
                String repo=fork.optString("repo"),url=asset.optString("url"),sha=asset.optString("sha256").toLowerCase(Locale.ROOT);
                if(!validRelease(repo,url)||!sha.matches("[a-f0-9]{64}"))continue;
                String key=port.optString("id")+"#"+repo;
                if(!seen.add(key))continue;
                String platform=port.optString("original_platform","Other");
                // Popularity belongs to this build/fork, not every sibling build.
                long downloads=fork.has("downloads")?fork.optLong("downloads",-1):
                        forks.length()==1?port.optLong("downloads",-1):-1;
                JSONObject rating=fork.optJSONObject("rating");
                if(rating==null&&forks.length()==1)rating=port.optJSONObject("rating");
                int ratingCount=rating==null?0:Math.max(0,rating.optInt("n"));
                double average=rating==null?-1:rating.optDouble("avg",-1);
                if(ratingCount==0||!Double.isFinite(average)||average<0||average>5){average=-1;ratingCount=0;}
                JSONObject entry=new JSONObject().put("id",key)
                        .put("gameId",port.optString("id")).put("addedAt",port.optString("added_at",""))
                        .put("name",port.optString("game",port.optString("name",repo)))
                        .put("portName",port.optString("name",repo))
                        .put("description",port.optString("description",""))
                        .put("type",port.optString("type","port")).put("platformId",platform)
                        .put("platform",englishPlatform(platforms.getOrDefault(platform,platform)))
                        .put("repo",repo).put("package",fork.optString("package",""))
                        .put("signer",fork.optString("signer_sha256","").toLowerCase(Locale.ROOT))
                        .put("version",release.optString("tag",""))
                        .put("publishedAt",release.optString("published_at",""))
                        .put("downloads",Math.max(-1,downloads)).put("rating",average).put("ratingCount",ratingCount)
                        .put("art",port.optJSONObject("art")==null?new JSONObject():port.getJSONObject("art"))
                        .put("url",url).put("sha256",sha).put("size",asset.optLong("size",-1))
                        .put("assetName",asset.getString("name"))
                        .put("requirements",port.optJSONObject("requirements")==null?new JSONObject():port.getJSONObject("requirements"))
                        .put("assets",fork.optJSONArray("assets")!=null?fork.getJSONArray("assets"):
                                port.optJSONArray("assets")==null?new JSONArray():port.getJSONArray("assets"));
                useEnglish(entry);result.put(entry);
            }
        }
        if(result.length()==0)throw new IOException("No downloadable Android releases found.");
        return result;
    }
    static boolean validRelease(String repo,String raw) {
        if(!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))return false;
        try {
            URL url=ModRepository.https(raw);
            return url.getHost().equalsIgnoreCase("github.com")&&url.getPort()==-1&&
                    url.getPath().toLowerCase(Locale.ROOT).startsWith("/"+repo.toLowerCase(Locale.ROOT)+"/releases/download/");
        }catch(Exception e){return false;}
    }
    static String englishPlatform(String value) {
        String key=value.trim().toLowerCase(Locale.ROOT);
        if(Arrays.asList("other","otra","otras","otro","otros").contains(key))return "Other";
        return value;
    }
    static void useEnglish(JSONObject entry) throws JSONException {
        if(entry.has("platform"))entry.put("platform",englishPlatform(entry.optString("platform")));
        if(entry.has("portName"))entry.put("portName",EnglishCatalog.text(entry.optString("portName")));
        if(entry.has("name"))entry.put("name",EnglishCatalog.title(entry,entry.optString("name")));
        if(entry.has("description"))entry.put("description",EnglishCatalog.text(entry.optString("description")));
    }
    static String incompatibility(JSONObject entry,int sdk,String[] supported) {
        JSONObject req=entry.optJSONObject("requirements");
        if(req==null)return "";
        int min=req.optInt("min_sdk",0);
        if(min>sdk)return "Requires Android API "+min;
        JSONArray abi=req.optJSONArray("abi");
        if(abi!=null&&abi.length()>0) {
            for(String device:supported)for(int i=0;i<abi.length();i++)if(device.equals(abi.optString(i)))return "";
            return "Not built for this device’s CPU";
        }
        return "";
    }
}
