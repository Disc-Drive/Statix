package app.modport;

import android.text.Html;
import org.json.*;
import java.net.URL;
import java.util.*;
import java.util.regex.*;

/** Parses data, never executes scripts from third-party directories. */
final class CatalogAdapters {
    static JSONArray openPorts(String json) throws Exception {
        JSONObject root=new JSONObject(json);
        if(!"openportsgames/catalog".equals(root.optString("schema"))||root.optInt("version")!=2)
            throw new java.io.IOException("Unsupported OpenPortsGames catalog.");
        JSONArray ports=root.getJSONArray("ports"),result=new JSONArray();
        if(ports.length()>10000)throw new java.io.IOException("Catalog is too large.");
        for(int i=0;i<ports.length();i++){
            JSONObject port=ports.getJSONObject(i);JSONArray targets=port.optJSONArray("platforms");
            if(!contains(targets,"android")||!"game".equals(port.optString("kind","game")))continue;
            String repo="";JSONArray sources=port.optJSONArray("sources");
            if(sources!=null)for(int j=0;j<sources.length();j++){
                repo=repo(sources.optString(j));if(!repo.isEmpty())break;
            }
            JSONArray systems=port.optJSONArray("originalSystems");
            String platform=systems==null?"Other":systems.optString(0,"Other");
            if(contains(systems,"Game Boy Color"))platform="Game Boy Color";
            JSONObject entry=entry("openports",port.optString("id"),port.optString("game"),
                    platform,repo,"https://openportsgames.com/en/ports/"+port.optString("id")+"/");
            entry.put("type",type(port.optString("portType"))).put("description",port.optString("summary"));
            JSONObject release=port.optJSONObject("release");
            if(release!=null)entry.put("version",release.optString("version")).put("publishedAt",date(release.optString("date")));
            JSONObject cover=port.optJSONObject("cover");if(cover!=null)entry.put("candidateCover",cover.optString("src"));
            JSONArray links=port.optJSONArray("downloads");
            if(links!=null)for(int j=0;j<links.length();j++){
                JSONObject link=links.optJSONObject(j);if(link==null)continue;
                String url=link.optString("url");
                if(url.toLowerCase(Locale.ROOT).endsWith(".apk")&&RecompCatalog.validRelease(repo,url)){
                    entry.put("releaseHint",url);
                    String hash=link.optString("sha256").toLowerCase(Locale.ROOT);
                    if(hash.matches("[a-f0-9]{64}"))entry.put("url",url).put("sha256",hash);
                    break;
                }
            }
            if(!entry.optString("name").isEmpty())result.put(entry);
        }
        return result;
    }
    static JSONArray droidPorts(String html) throws Exception {
        Matcher scripts=Pattern.compile("<script\\b([^>]*)>(.*?)</script>",Pattern.CASE_INSENSITIVE|Pattern.DOTALL).matcher(html);
        String data=null;
        while(scripts.find())if("catalog-data".equals(attribute(scripts.group(1),"id"))){data=scripts.group(2);break;}
        if(data==null)throw new java.io.IOException("DroidPorts catalog data was not found.");
        JSONArray ports=new JSONArray(data),result=new JSONArray();
        if(ports.length()>3000)throw new java.io.IOException("Catalog is too large.");
        for(int i=0;i<ports.length();i++){
            JSONObject port=ports.getJSONObject(i);String id=port.optString("id");
            if(!id.matches("[a-zA-Z0-9_-]+"))continue;
            String platform=port.optString("platform");
            if(platform.contains("/")&&"pc-retail-required".equals(port.optString("assets")))platform="PC";
            JSONObject entry=entry("droidports",id,port.optString("title"),platform,"",
                    "https://droidports.com/games/"+id+"/");
            entry.put("description",port.optString("description")).put("type",type(port.optString("type")));
            entry.put("storeOnly","commercial-purchase".equals(port.optString("assets")));
            result.put(entry);
        }
        return result;
    }
    static JSONArray recompediaDirectory(String html) throws Exception {
        Matcher cards=Pattern.compile("<a\\b([^>]*class=[\"'][^\"']*game-tile[^\"']*[\"'][^>]*)>(.*?)</a>",
                Pattern.CASE_INSENSITIVE|Pattern.DOTALL).matcher(html);
        JSONArray result=new JSONArray();Set<String> seen=new HashSet<>();
        while(cards.find()){
            String path=attribute(cards.group(1),"href");
            if(!path.matches("/(?:recomp|decomp)/[a-z0-9-]+")&&!"/bloodborne-android".equals(path))continue;
            if(!seen.add(path))continue;
            String name=classText(cards.group(2),"game-tile-name");
            if(!name.isEmpty())result.put(new JSONObject().put("name",name).put("page","https://recompedia.com"+path));
        }
        if(result.length()==0||result.length()>120)throw new java.io.IOException("Recompedia Android listings were not found.");
        return result;
    }
    static JSONArray recompediaGame(String html,String page) throws Exception {
        String heading=classText(html,"eyebrow"),platform=fact(html,"Original platform"),name=heading;
        int dot=heading.lastIndexOf('·');if(dot>=0){name=heading.substring(0,dot).trim();if(platform.isEmpty())platform=heading.substring(dot+1).trim();}
        if(name.isEmpty())throw new java.io.IOException("Game identity was not found.");
        JSONArray result=new JSONArray();String id=page.substring(page.lastIndexOf('/')+1);
        Matcher rows=Pattern.compile("<tr\\b[^>]*>(.*?)</tr>",Pattern.CASE_INSENSITIVE|Pattern.DOTALL).matcher(html);
        while(rows.find()){
            List<String> cells=new ArrayList<>();Matcher cell=Pattern.compile("<td\\b[^>]*>(.*?)</td>",Pattern.CASE_INSENSITIVE|Pattern.DOTALL).matcher(rows.group(1));
            while(cell.find())cells.add(cell.group(1));
            if(cells.size()<5||!Pattern.compile("\\bAndroid\\b",Pattern.CASE_INSENSITIVE).matcher(plain(cells.get(4))).find())continue;
            String repo=firstRepo(cells.get(0));if(repo.isEmpty())continue;
            JSONObject entry=entry("recompedia",id,name,platform,repo,page);
            entry.put("type",type(plain(cells.get(1)))).put("version",plain(cells.get(2)))
                    .put("description",classText(cells.get(0),"g-note"));
            result.put(entry);
        }
        // Some Android-only pages use the summary facts instead of a versions table.
        if(result.length()==0&&fact(html,"Runs on").toLowerCase(Locale.ROOT).contains("android")){
            String repo=firstRepo(factHtml(html,"Project"));
            if(!repo.isEmpty())result.put(entry("recompedia",id,name,platform,repo,page));
        }
        if(result.length()==0)result.put(entry("recompedia",id,name,platform,"",page));
        return result;
    }
    static JSONObject entry(String source,String id,String name,String original,String repo,String page) throws JSONException {
        if("gloom".equals(CatalogMerge.titleKey(name)))original="Amiga";
        String platform=CatalogMerge.platform(original);
        String label="openports".equals(source)?"OpenPortsGames":"droidports".equals(source)?"DroidPorts":"Recompedia";
        JSONObject record=new JSONObject().put("id",source+":"+id+"#"+repo).put("gameId",id)
                .put("name",plain(name)).put("portName",plain(name)).put("platformId",platform)
                .put("platform",CatalogMerge.platformLabel(platform)).put("repo",repo).put("package","")
                .put("type","port").put("version","").put("description","").put("sourcePage",page)
                .put("url","").put("sha256","").put("size",-1).put("assetName","")
                .put("downloads",-1).put("rating",-1).put("ratingCount",0).put("addedAt","").put("publishedAt","")
                .put("requirements",new JSONObject()).put("art",new JSONObject()).put("assets",new JSONArray())
                .put("catalogs",new JSONArray().put(new JSONObject().put("id",source).put("name",label).put("url",page)));
        RecompCatalog.useEnglish(record);return record;
    }
    static String repo(String raw){
        try{
            URL url=ModRepository.https(raw);
            if(!"github.com".equalsIgnoreCase(url.getHost())||url.getPort()!=-1)return "";
            String[] parts=url.getPath().split("/");
            if(parts.length<3)return "";
            String repo=parts[1]+"/"+parts[2].replaceFirst("\\.git$","");
            return repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")?repo:"";
        }catch(Exception invalid){return "";}
    }
    static String firstRepo(String html){
        Matcher links=Pattern.compile("href=[\"'](https://github\\.com/[^\"']+)[\"']",Pattern.CASE_INSENSITIVE).matcher(html);
        while(links.find()){String repo=repo(links.group(1));if(!repo.isEmpty())return repo;}return "";
    }
    static String attribute(String html,String key){
        Matcher m=Pattern.compile("\\b"+key+"\\s*=\\s*[\"']([^\"']*)[\"']",Pattern.CASE_INSENSITIVE).matcher(html);
        return m.find()?Html.fromHtml(m.group(1),Html.FROM_HTML_MODE_LEGACY).toString():"";
    }
    static String classText(String html,String cls){
        Matcher m=Pattern.compile("<([a-z0-9]+)\\b[^>]*class=[\"'][^\"']*\\b"+cls+"\\b[^\"']*[\"'][^>]*>(.*?)</\\1>",
                Pattern.CASE_INSENSITIVE|Pattern.DOTALL).matcher(html);
        return m.find()?plain(m.group(2)):"";
    }
    static String factHtml(String html,String label){
        Matcher m=Pattern.compile("<dt>\\s*"+Pattern.quote(label)+"\\s*</dt>\\s*<dd\\b[^>]*>(.*?)</dd>",Pattern.CASE_INSENSITIVE|Pattern.DOTALL).matcher(html);
        return m.find()?m.group(1):"";
    }
    private static String fact(String html,String label){return plain(factHtml(html,label));}
    static String plain(String html){return Html.fromHtml(html,Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\s+"," ").trim();}
    private static String date(String date){return date.matches("\\d{4}-\\d{2}-\\d{2}")?date+"T00:00:00Z":date;}
    private static boolean contains(JSONArray array,String value){if(array!=null)for(int i=0;i<array.length();i++)if(value.equals(array.optString(i)))return true;return false;}
    private static String type(String raw){String s=raw.toLowerCase(Locale.ROOT);return s.contains("recomp")?"recomp":s.contains("decomp")?"decomp":"port";}
}
