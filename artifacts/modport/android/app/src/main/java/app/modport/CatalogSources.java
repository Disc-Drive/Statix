package app.modport;

import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Independent source caches: an unavailable directory cannot erase the library. */
final class CatalogSources {
    static final String[] IDS={"recompa","openports","droidports","recompedia"};
    static final String[] NAMES={"Recompa","OpenPortsGames","DroidPorts","Recompedia"};
    static final String[] URLS={RecompCatalog.URL,"https://openportsgames.com/api/ports.json",
            "https://droidports.com/games/","https://recompedia.com/platform/android"};
    static final class Update {
        final CatalogMerge.Result merged;
        final JSONObject cache,status;
        final String warning;
        Update(CatalogMerge.Result merged,JSONObject cache,JSONObject status,String warning){
            this.merged=merged;this.cache=cache;this.status=status;this.warning=warning;
        }
    }
    static Update fetch(ModStore store) throws Exception {
        JSONObject old=store.state.optJSONObject("catalogCaches");
        JSONObject cache=old==null?new JSONObject():new JSONObject(old.toString()),status=new JSONObject();
        JSONArray previous=store.recomps();
        if(!cache.has("recompa"))cache.put("recompa",previous);
        final JSONArray savedRecompedia=cache.optJSONArray("recompedia");
        ExecutorService pool=Executors.newFixedThreadPool(4);
        List<Future<JSONArray>> pending=new ArrayList<>();
        for(int i=0;i<IDS.length;i++){
            final int source=i;
            pending.add(pool.submit(()->{
                String payload=read(URLS[source],source==1?12*1024*1024:24*1024*1024);
                switch(source){
                    case 0:return primary(payload);
                    case 1:return CatalogAdapters.openPorts(payload);
                    case 2:return CatalogAdapters.droidPorts(payload);
                    default:return recompedia(payload,savedRecompedia);
                }
            }));
        }
        List<JSONArray> catalogs=new ArrayList<>();List<String> warnings=new ArrayList<>();
        try{
            for(int i=0;i<IDS.length;i++){
                String id=IDS[i];JSONObject state=new JSONObject().put("name",NAMES[i]);
                try{
                    JSONArray entries=pending.get(i).get(150,TimeUnit.SECONDS);
                    if(entries.length()==0)throw new IOException("No Android listings returned.");
                    cache.put(id,entries);state.put("updatedAt",System.currentTimeMillis()).put("cached",false);
                    int incomplete=0;for(int j=0;j<entries.length();j++)if(!entries.getJSONObject(j).optString("sourceWarning").isEmpty())incomplete++;
                    if(incomplete>0){
                        state.put("warning",incomplete+" project pages could not be refreshed.");
                        warnings.add(NAMES[i]+": "+state.getString("warning"));
                    }
                }catch(Exception error){
                    Throwable cause=error instanceof ExecutionException&&error.getCause()!=null?error.getCause():error;
                    String message=cause.getMessage()==null?"Could not reach this catalog.":cause.getMessage();
                    state.put("error",message).put("cached",true);
                    JSONObject last=store.state.optJSONObject("catalogStatus");
                    JSONObject lastState=last==null?null:last.optJSONObject(id);
                    state.put("updatedAt",lastState==null?0:lastState.optLong("updatedAt"));
                    warnings.add(NAMES[i]+": "+message+(cache.has(id)?" Using saved listings.":""));
                }
                JSONArray entries=cache.optJSONArray(id);if(entries==null)entries=new JSONArray();
                state.put("count",entries.length());status.put(id,state);catalogs.add(entries);
            }
        }finally{pool.shutdownNow();}
        CatalogMerge.Result merged=CatalogMerge.combine(catalogs,previous);
        if(merged.entries.length()==0)throw new IOException(String.join("\n",warnings));
        return new Update(merged,cache,status,String.join("\n",warnings));
    }
    private static JSONArray primary(String json) throws Exception {
        JSONArray entries=RecompCatalog.parse(json);
        for(int i=0;i<entries.length();i++){
            JSONObject entry=entries.getJSONObject(i);
            entry.put("catalogs",new JSONArray().put(new JSONObject().put("id","recompa")
                    .put("name","Recompa").put("url","https://recompa.app/")));
        }
        return entries;
    }
    private static JSONArray recompedia(String directory,JSONArray saved) throws Exception {
        JSONArray pages=CatalogAdapters.recompediaDirectory(directory),result=new JSONArray();
        ExecutorService pool=Executors.newFixedThreadPool(4);
        List<Future<JSONArray>> jobs=new ArrayList<>();
        try{
            for(int i=0;i<pages.length();i++){
                String page=pages.getJSONObject(i).getString("page");
                jobs.add(pool.submit(()->CatalogAdapters.recompediaGame(read(page,2*1024*1024),page)));
            }
            for(int i=0;i<jobs.size();i++){
                try{
                    JSONArray entries=jobs.get(i).get(30,TimeUnit.SECONDS);
                    for(int j=0;j<entries.length();j++)result.put(entries.getJSONObject(j));
                }catch(Exception failed){
                    JSONObject page=pages.getJSONObject(i);String url=page.getString("page");boolean restored=false;
                    if(saved!=null)for(int j=0;j<saved.length();j++){
                        JSONObject old=saved.getJSONObject(j);
                        if(url.equals(old.optString("sourcePage"))){
                            result.put(new JSONObject(old.toString()).put("sourceWarning","Project details could not be refreshed."));restored=true;
                        }
                    }
                    if(!restored)result.put(CatalogAdapters.entry("recompedia",url.substring(url.lastIndexOf('/')+1),
                            page.getString("name"),"Other","",url).put("sourceWarning","Project details could not be refreshed."));
                }
            }
            return result;
        }finally{pool.shutdownNow();}
    }
    static void apply(ModStore store,Update update) throws Exception {
        Map<String,Object> previous=new LinkedHashMap<>();
        for(String key:new String[]{"recomps","recompFetchedAt","catalogCaches","catalogStatus","recompAliases","catalogVersion"})
            previous.put(key,store.state.opt(key));
        JSONObject aliases=new JSONObject();for(Map.Entry<String,String> alias:update.merged.aliases.entrySet())aliases.put(alias.getKey(),alias.getValue());
        try{
            store.state.put("recomps",update.merged.entries).put("recompFetchedAt",System.currentTimeMillis())
                    .put("catalogCaches",update.cache).put("catalogStatus",update.status)
                    .put("recompAliases",aliases).put("catalogVersion",1);
            store.save();
        }catch(Exception error){
            for(Map.Entry<String,Object> old:previous.entrySet())if(old.getValue()==null)store.state.remove(old.getKey());else store.state.put(old.getKey(),old.getValue());
            throw error;
        }
    }
    static void settings(MainActivity ui,LinearLayout parent,ModStore store){
        LinearLayout card=ui.card(parent);card.addView(ui.heading("Catalogs",19,MainActivity.INK));
        JSONObject states=store.state.optJSONObject("catalogStatus");
        for(int i=0;i<IDS.length;i++){
            card.addView(ui.text(NAMES[i],15,MainActivity.INK));
            JSONObject state=states==null?null:states.optJSONObject(IDS[i]);
            String detail=state==null?"Not refreshed":state.optInt("count")+" listings"+(state.optBoolean("cached")?" · saved copy":"");
            card.addView(ui.text(detail,12,MainActivity.MUTED));
            if(state!=null&&!state.optString("error").isEmpty())card.addView(ui.text(state.optString("error"),12,MainActivity.ORANGE));
            if(state!=null&&!state.optString("warning").isEmpty())card.addView(ui.text(state.optString("warning"),12,MainActivity.ORANGE));
        }
        card.addView(ui.button("Refresh catalogs",false,()->RecompScreen.refresh(ui,store)));
    }
    static String read(String raw,int maximum) throws Exception {
        URL url=ModRepository.https(raw);
        Set<String> hosts=new HashSet<>(Arrays.asList("recompa.app","openportsgames.com","droidports.com","recompedia.com",
                "api.github.com","github.com","release-assets.githubusercontent.com","objects.githubusercontent.com"));
        for(int redirects=0;redirects<5;redirects++){
            if(url.getPort()!=-1||!hosts.contains(url.getHost().toLowerCase(Locale.ROOT)))throw new IOException("Unsupported catalog host.");
            HttpURLConnection connection=(HttpURLConnection)url.openConnection();
            connection.setConnectTimeout(10000);connection.setReadTimeout(15000);connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent","Statix/0.8.6 Android catalog client");
            connection.setRequestProperty("Accept","application/json, text/html;q=0.9, text/plain;q=0.8");
            try{
                int code=connection.getResponseCode();
                if(code>=300&&code<400){
                    String location=connection.getHeaderField("Location");
                    if(location==null)throw new IOException("Catalog redirect is missing a destination.");
                    url=ModRepository.https(new URL(url,location).toString());continue;
                }
                if(code<200||code>=300)throw new IOException(code==403||code==429?"Source access is limited; try again later.":"Catalog returned HTTP "+code+".");
                if(connection.getContentLengthLong()>maximum)throw new IOException("Catalog response is too large.");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(InputStream input=connection.getInputStream()){
                    byte[] buffer=new byte[16384];int n;
                    while((n=input.read(buffer))!=-1){if(bytes.size()+n>maximum)throw new IOException("Catalog response is too large.");bytes.write(buffer,0,n);}
                }
                return bytes.toString("UTF-8");
            }finally{connection.disconnect();}
        }
        throw new IOException("Too many catalog redirects.");
    }
}
