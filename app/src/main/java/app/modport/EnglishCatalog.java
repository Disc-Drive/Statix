package app.modport;

import org.json.JSONObject;
import java.io.*;
import java.util.*;

/** English presentation overrides. Artwork is opt-in after checking the actual image. */
final class EnglishCatalog {
    private static final Map<String,String> TITLES=new HashMap<>();
    private static final Map<String,String> COVERS=new HashMap<>();
    private static final Map<String,String> ORIGINAL_PLATFORMS=new HashMap<>();
    static {
        // Reviewed image URLs are pinned, not taken from a changing regional default.
        try(InputStream input=EnglishCatalog.class.getResourceAsStream("/english-covers.properties")){
            if(input==null)throw new IOException("Missing English artwork registry");
            Properties reviewed=new Properties();reviewed.load(input);
            for(String game:reviewed.stringPropertyNames())COVERS.put(game,reviewed.getProperty(game));
        }catch(IOException error){throw new ExceptionInInitializerError(error);}
        TITLES.put("gen1recomp","Pokémon Red & Blue");
        TITLES.put("gen2recomped","Pokémon Gold & Silver");
        TITLES.put("devilutionx","Diablo & Hellfire");
        TITLES.put("igor","Igor: Objective Uikokahonia");
        TITLES.put("dw3-ds","Digimon World 3");
        TITLES.put("black-android","BLACK");
        ORIGINAL_PLATFORMS.put("black-android","xbox");
        for(String id:new String[]{"soh","2ship2harkinian"})ORIGINAL_PLATFORMS.put(id,"n64");
        for(String id:new String[]{"cubeevil4","paper-cut"})ORIGINAL_PLATFORMS.put(id,"gamecube");
        for(String id:new String[]{"dw3-ds","silent-hill-decomp"})ORIGINAL_PLATFORMS.put(id,"ps1");
        for(String id:new String[]{"emerald-recomp","ffta-recomp","fire-emblem-ss-recomp","shiningsource","legacytrilogy-thor"})
            ORIGINAL_PLATFORMS.put(id,"gba");
        ORIGINAL_PLATFORMS.put("eidos","ds");
        ORIGINAL_PLATFORMS.put("starfox-enhanced","snes");
        ORIGINAL_PLATFORMS.put("ultima3","nes");
        ORIGINAL_PLATFORMS.put("tetroiddx","gbc");
        ORIGINAL_PLATFORMS.put("shadow-of-the-colossus-android-port","ps2");
        ORIGINAL_PLATFORMS.put("dissidia012-pc","psp");
        ORIGINAL_PLATFORMS.put("rainbow-six-three-recomp","xbox");
        cover("007-project-russia","co3dlt");
        cover("0ad-android-releases","cobzs9");
        cover("3dworldrecomp","cob8wh");
        cover("3perecomp","co5tmw");
        cover("3u-native","co7lh7");
        cover("720-degrees-pc-port","co2xwc");
        cover("a-short-hike","co6e83");
        cover("ac3-decomp","co8duy");
        cover("acgc","co3wmn");
        cover("acnh-recomp","co3wls");
        cover("adolfheim","co20u0");
        cover("aerofoil","co1xd6");
        COVERS.put("gen1recomp","https://www.video-games-museum.com/en/boxart/Game%20Boy/1465_us-Pokemon-Red-Version.jpg");
        COVERS.put("gen2recomped","https://www.video-games-museum.com/en/boxart/Game%20Boy%20Color/1461_us-Pokemon-Gold-Version.jpg");
        COVERS.put("devilutionx","https://upload.wikimedia.org/wikipedia/en/d/d9/HellfireCoverSmall.jpg");
    }
    private static void cover(String game,String image){
        COVERS.put(game,"https://images.igdb.com/igdb/image/upload/t_cover_big_2x/"+image+".jpg");
    }
    static String key(JSONObject entry){
        String key=entry.optString("gameId","");
        if(key.isEmpty())key=entry.optString("id","").split("#",2)[0];
        return key;
    }
    static String title(JSONObject entry,String fallback){
        return TITLES.getOrDefault(key(entry),text(fallback));
    }
    static String text(String value){
        return value.replace("Pokémon Rojo y Azul","Pokémon Red & Blue")
                .replace("Pokemon Rojo y Azul","Pokémon Red & Blue")
                .replace("Pokémon Oro y Plata","Pokémon Gold & Silver")
                .replace("Pokemon Oro y Plata","Pokémon Gold & Silver")
                .replace("Diablo y Hellfire","Diablo & Hellfire")
                .replace("Igor: Objetivo Uikokahonia","Igor: Objective Uikokahonia")
                .replace("Sonic 1 y 2","Sonic 1 & 2")
                .replaceAll("(?i)\\bpara\\s+android\\b","for Android");
    }
    static String artwork(JSONObject entry,String kind){
        // A provider's default/IGDB image is not evidence of its language or even its game.
        // Unknown images stay hidden; the caller draws an English-title portrait instead.
        if("logo".equals(kind))return "";
        String platform=entry.optString("platformId");
        String artwork=entry.optString("artworkId",key(entry));
        String original=ORIGINAL_PLATFORMS.get(artwork);
        if(original!=null&&!platform.isEmpty()&&!original.equals(platform))return "";
        return COVERS.getOrDefault(artwork,"");
    }
}
