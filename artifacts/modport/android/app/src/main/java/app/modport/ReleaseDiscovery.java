package app.modport;

import android.os.Build;
import org.json.*;
import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/** Resolves only actual author-published APKs with an independent release digest. */
final class ReleaseDiscovery {
    static JSONObject resolve(JSONObject listing) throws Exception {
        String repo=listing.optString("repo");
        if(repo.isEmpty()){
            String page=listing.optString("sourcePage");
            if(!page.startsWith("https://droidports.com/games/"))throw new IOException("This listing links to a setup guide, not an Android release.");
            String html=CatalogSources.read(page,3*1024*1024);
            Matcher links=Pattern.compile("href=[\"'](https://github\\.com/[^\"']+/releases(?:/[^\"']*)?)[\"']",Pattern.CASE_INSENSITIVE).matcher(html);
            if(links.find())repo=CatalogAdapters.repo(links.group(1));
            if(repo.isEmpty())throw new IOException("No author's GitHub release was found. Open the setup guide.");
        }
        if(!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))throw new IOException("Invalid project repository.");
        JSONArray releases=new JSONArray(CatalogSources.read("https://api.github.com/repos/"+repo+"/releases?per_page=10",3*1024*1024));
        return select(listing,repo,releases,(url)->CatalogSources.read(url,128*1024));
    }
    interface ChecksumText {String read(String url) throws Exception;}
    static JSONObject select(JSONObject listing,String repo,JSONArray releases,ChecksumText checksums) throws Exception {
        for(int i=0;i<Math.min(10,releases.length());i++){
            JSONObject release=releases.getJSONObject(i);if(release.optBoolean("draft"))continue;
            JSONArray assets=release.optJSONArray("assets");if(assets==null)continue;
            JSONObject chosen=null;int best=-1;
            for(int j=0;j<assets.length();j++){
                JSONObject asset=assets.getJSONObject(j);String name=asset.optString("name"),url=asset.optString("browser_download_url");
                if(!name.toLowerCase(Locale.ROOT).endsWith(".apk")||!RecompCatalog.validRelease(repo,url))continue;
                int score=score(name);if(score>best){chosen=asset;best=score;}
            }
            if(chosen==null)continue;
            String hash=chosen.optString("digest").replaceFirst("^sha256:","").toLowerCase(Locale.ROOT);
            if(!hash.matches("[a-f0-9]{64}")){
                String name=chosen.getString("name");
                for(int j=0;j<assets.length();j++){
                    JSONObject asset=assets.getJSONObject(j);String file=asset.optString("name").toLowerCase(Locale.ROOT);
                    if(!(file.equals(name.toLowerCase(Locale.ROOT)+".sha256")||
                            Arrays.asList("sha256sums","sha256sums.txt","sha256sum.txt","checksums.sha256","checksums.txt").contains(file)))continue;
                    String url=asset.optString("browser_download_url");if(!RecompCatalog.validRelease(repo,url))continue;
                    String text=checksums.read(url);
                    Matcher lines=Pattern.compile("(?im)^([a-f0-9]{64})\\s+\\*?"+Pattern.quote(name)+"\\s*$").matcher(text);
                    if(lines.find()){hash=lines.group(1).toLowerCase(Locale.ROOT);break;}
                    if(file.equals(name.toLowerCase(Locale.ROOT)+".sha256")&&text.trim().matches("[a-fA-F0-9]{64}")){
                        hash=text.trim().toLowerCase(Locale.ROOT);break;
                    }
                }
            }
            if(!hash.matches("[a-f0-9]{64}"))throw new IOException("This APK has no published SHA-256 checksum. Open the project's releases instead.");
            return new JSONObject(listing.toString()).put("repo",repo).put("url",chosen.getString("browser_download_url"))
                    .put("sha256",hash).put("size",chosen.optLong("size",-1)).put("assetName",chosen.getString("name"))
                    .put("version",release.optString("tag_name")).put("publishedAt",release.optString("published_at"))
                    .put("downloads",chosen.optLong("download_count",-1));
        }
        throw new IOException("This project has not published an Android APK. Open its setup guide.");
    }
    private static int score(String name){
        String value=name.toLowerCase(Locale.ROOT);
        boolean arm64=Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a");
        boolean x86=Arrays.asList(Build.SUPPORTED_ABIS).stream().anyMatch(a->a.startsWith("x86"));
        if(value.contains("x86"))return x86?5:-1;
        if(value.contains("arm64")||value.contains("aarch64"))return arm64?8:-1;
        if(value.contains("universal"))return 7;
        if(value.contains("armeabi")||value.contains("armv7"))return Arrays.asList(Build.SUPPORTED_ABIS).contains("armeabi-v7a")?4:-1;
        return 6;
    }
}
