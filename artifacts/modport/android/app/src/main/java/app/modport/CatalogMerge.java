package app.modport;

import org.json.*;
import java.text.Normalizer;
import java.util.*;

/** Stable game identities, with separate author builds and catalog references. */
final class CatalogMerge {
    static final class Result {
        final JSONArray entries;
        final Map<String,String> aliases;
        final int duplicates;
        Result(JSONArray entries,Map<String,String> aliases,int duplicates){
            this.entries=entries;this.aliases=aliases;this.duplicates=duplicates;
        }
    }
    static String titleKey(String title){
        String key=Normalizer.normalize(EnglishCatalog.text(title),Normalizer.Form.NFD)
                .replaceAll("(?i)^the\\s+","")
                .replaceAll("(?i)\\s*:?\\s+recompiled\\s*$","")
                .replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replace("&","and")
                .replaceAll("[^a-z0-9]","");
        switch(key){
            case "anothermetroid2remakeam2r":case "anothermetroid2remake":return "am2r";
            case "3dpinballforwindowsspacecadet":case "3dpinballspacecadet":return "spacecadetpinball";
            case "grandtheftautoivliberty":return "grandtheftautoiv";
            case "elderscrollsiiimorrowind":return "morrowind";
            case "fallout1":return "fallout";
            case "forzahorizon2012":return "forzahorizon";
            default:return key;
        }
    }
    static String platform(String raw){
        String key=titleKey(raw);
        switch(key){
            case "n64":case "nintendo64":return "n64";
            case "ps1":case "psx":case "playstation":case "sonyplaystation":return "ps1";
            case "ps2":case "playstation2":return "ps2";
            case "ps3":case "playstation3":return "ps3";
            case "ps4":case "playstation4":return "ps4";
            case "ps5":case "playstation5":return "ps5";
            case "psp":case "playstationportable":return "psp";
            case "psvita":case "playstationvita":return "psvita";
            case "gc":case "gamecube":case "gcn":case "nintendogamecube":return "gamecube";
            case "snes":case "supernintendo":case "supernintendoentertainmentsystem":return "snes";
            case "nes":case "nintendoentertainmentsystem":return "nes";
            case "ds":case "nds":case "nintendods":return "ds";
            case "3ds":case "nintendo3ds":return "3ds";
            case "gba":case "gameboyadvance":return "gba";
            case "gb":case "gameboy":return "gb";
            case "gbc":case "gameboycolor":return "gbc";
            case "wii":case "nintendowii":return "wii";
            case "wiiu":case "nintendowiiu":return "wiiu";
            case "switch":case "nintendoswitch":return "switch";
            case "switch2":case "nintendoswitch2":return "switch2";
            case "xbox":case "microsoftxbox":return "xbox";
            case "xbox360":return "xbox360";
            case "windows":case "pc":case "dos":case "msdos":case "linux":return "pc";
            case "segagenesis":case "megadrive":case "genesis":return "genesis";
            case "commodoreamiga":case "amiga":return "amiga";
            case "segasaturn":case "saturn":return "saturn";
            case "segadreamcast":case "dreamcast":return "dreamcast";
            case "segamastersystem":case "mastersystem":return "mastersystem";
            case "32x":case "sega32x":return "32x";
            case "unknown":case "other":case "":return "other";
            default:return key;
        }
    }
    static String platformLabel(String id){
        switch(id){
            case "n64":return "Nintendo 64";case "ps1":return "PlayStation";
            case "ps2":return "PlayStation 2";case "ps3":return "PlayStation 3";
            case "ps4":return "PlayStation 4";case "ps5":return "PlayStation 5";
            case "psp":return "PlayStation Portable";case "psvita":return "PlayStation Vita";
            case "gamecube":return "GameCube";case "snes":return "Super Nintendo";
            case "nes":return "NES";case "gba":return "Game Boy Advance";
            case "gb":return "Game Boy";case "gbc":return "Game Boy Color";
            case "ds":return "Nintendo DS";case "3ds":return "Nintendo 3DS";
            case "switch":return "Nintendo Switch";case "switch2":return "Nintendo Switch 2";
            case "wii":return "Wii";case "wiiu":return "Wii U";case "xbox":return "Xbox";
            case "xbox360":return "Xbox 360";case "pc":return "PC";case "genesis":return "Genesis";
            case "amiga":return "Amiga";case "saturn":return "Sega Saturn";case "dreamcast":return "Dreamcast";
            case "mastersystem":return "Master System";case "32x":return "32X";case "arcade":return "Arcade";
            case "atari":return "Atari";case "ios":return "iOS";case "android":return "Android";
            case "j2me":return "Java ME (J2ME)";
            default:return "Other";
        }
    }
    static boolean downloadable(JSONObject entry){
        return RecompCatalog.validRelease(entry.optString("repo"),entry.optString("url"))&&
                entry.optString("sha256").matches("[a-f0-9]{64}");
    }
    static Result combine(List<JSONArray> catalogs,JSONArray previous) throws JSONException {
        Map<String,String> stable=new HashMap<>(),aliases=new HashMap<>(),usedIds=new HashMap<>(),covers=new HashMap<>();
        Map<String,JSONObject> checkedReleases=new HashMap<>();
        for(int i=0;i<previous.length();i++){
            JSONObject entry=previous.optJSONObject(i);if(entry==null)continue;
            stable.putIfAbsent(identity(entry),RecompLibrary.key(entry));
            usedIds.putIfAbsent(RecompLibrary.key(entry),identity(entry));
            if(downloadable(entry))checkedReleases.put(entry.optString("id"),entry);
            if(!EnglishCatalog.artwork(entry,"cover").isEmpty())
                covers.putIfAbsent(identity(entry),entry.optString("artworkId",RecompLibrary.key(entry)));
        }
        if(!catalogs.isEmpty())for(int i=0;i<catalogs.get(0).length();i++){
            JSONObject entry=catalogs.get(0).getJSONObject(i);
            if(!EnglishCatalog.artwork(entry,"cover").isEmpty())
                covers.putIfAbsent(identity(entry),entry.optString("artworkId",RecompLibrary.key(entry)));
        }
        LinkedHashMap<String,List<JSONObject>> groups=new LinkedHashMap<>();
        Map<String,List<JSONObject>> authors=new HashMap<>();
        if(!catalogs.isEmpty())for(int i=0;i<catalogs.get(0).length();i++){
            JSONObject entry=catalogs.get(0).getJSONObject(i);
            String repo=entry.optString("repo").toLowerCase(Locale.ROOT);
            if(!repo.isEmpty())authors.computeIfAbsent(repo,ignored->new ArrayList<>()).add(entry);
        }
        Map<String,JSONArray> references=new HashMap<>();int duplicates=0;
        for(JSONArray catalog:catalogs)for(int i=0;i<catalog.length();i++){
            JSONObject entry=new JSONObject(catalog.getJSONObject(i).toString());
            JSONObject checked=checkedReleases.get(entry.optString("id"));
            if(!downloadable(entry)&&checked!=null){
                JSONArray refs=entry.optJSONArray("catalogs");
                entry=new JSONObject(checked.toString());if(refs!=null)entry.put("catalogs",refs);
            }
            RecompCatalog.useEnglish(entry);
            String identity=identity(entry),old=RecompLibrary.key(entry);
            String canonical=stable.get(identity);
            if(canonical==null&&!entry.optString("repo").isEmpty()){
                Set<String> candidates=new HashSet<>();
                for(JSONObject known:authors.getOrDefault(entry.optString("repo").toLowerCase(Locale.ROOT),Collections.emptyList())){
                    String incomingPlatform=platform(entry.optString("platformId",entry.optString("platform")));
                    String knownPlatform=platform(known.optString("platformId",known.optString("platform")));
                    if((incomingPlatform.equals(knownPlatform)||"other".equals(incomingPlatform))&&
                            relatedTitles(entry.optString("name"),known.optString("name")))candidates.add(identity(known));
                }
                if(candidates.size()==1){
                    String known=candidates.iterator().next();
                    canonical=stable.get(known);
                    if(canonical==null){canonical=authors.get(entry.optString("repo").toLowerCase(Locale.ROOT)).stream()
                            .filter(e->identity(e).equals(known)).findFirst().map(RecompLibrary::key).orElse(null);}
                    if(canonical!=null){stable.put(identity,canonical);usedIds.putIfAbsent(canonical,known);}
                }
            }
            if(canonical==null){
                canonical=usedIds.containsKey(old)&&!identity.equals(usedIds.get(old))?artKey(entry):old;
                stable.put(identity,canonical);usedIds.put(canonical,identity);
            }
            aliases.putIfAbsent(old,canonical);
            entry.put("artworkId",covers.getOrDefault(usedIds.getOrDefault(canonical,identity),artKey(entry))).put("gameId",canonical);
            entry.put("platformId",platform(entry.optString("platformId",entry.optString("platform"))));
            entry.put("platform",platformLabel(entry.getString("platformId")));
            List<JSONObject> builds=groups.computeIfAbsent(canonical,ignored->new ArrayList<>());
            JSONArray refs=references.computeIfAbsent(canonical,ignored->new JSONArray());
            addReferences(refs,entry.optJSONArray("catalogs"));
            JSONObject duplicate=null;
            for(JSONObject existing:builds)if(sameBuild(existing,entry)){duplicate=existing;break;}
            if(duplicate!=null){
                duplicates++;
                // Never replace a checked APK with a directory's older release hint.
                if(!downloadable(duplicate)&&downloadable(entry)){builds.remove(duplicate);builds.add(entry);}
            }else builds.add(entry);
        }
        JSONArray result=new JSONArray();
        for(Map.Entry<String,List<JSONObject>> group:groups.entrySet()){
            List<JSONObject> builds=group.getValue();
            // Source-only game references are not alternative executable builds.
            if(builds.size()>1&&builds.stream().anyMatch(e->!e.optString("repo").isEmpty()))
                builds.removeIf(e->e.optString("repo").isEmpty());
            for(JSONObject entry:builds){
                entry.put("catalogs",references.get(group.getKey()));
                // Reuse the established game's approved cover, not an incoming
                // unreviewed image or an arbitrary regional default.
                result.put(entry);
            }
        }
        return new Result(result,aliases,duplicates);
    }
    private static String identity(JSONObject entry){
        String original=platform(entry.optString("platformId",entry.optString("platform")));
        return original+"|"+titleKey(EnglishCatalog.title(entry,entry.optString("name")));
    }
    private static boolean sameBuild(JSONObject a,JSONObject b){
        if(downloadable(a)&&downloadable(b)&&a.optString("sha256").equals(b.optString("sha256")))return true;
        String repoA=a.optString("repo"),repoB=b.optString("repo");
        if(repoA.isEmpty()||repoB.isEmpty())return repoA.isEmpty()&&repoB.isEmpty();
        if(!repoA.equalsIgnoreCase(repoB))return false;
        // A directory entry for the same author is provenance, not another build.
        if(!downloadable(a)||!downloadable(b))return true;
        if(a.optString("sha256").equals(b.optString("sha256")))return true;
        return a.optString("url").equals(b.optString("url"));
    }
    static String artKey(JSONObject entry){
        return "catalog-"+platform(entry.optString("platformId",entry.optString("platform")))+"-"+titleKey(entry.optString("name"));
    }
    private static boolean relatedTitles(String first,String second){
        String a=titleKey(first),b=titleKey(second);if(a.equals(b))return true;
        String shortName=a.length()<b.length()?a:b,longName=a.length()<b.length()?b:a;
        if(shortName.length()<7||(!longName.startsWith(shortName)&&!longName.endsWith(shortName)))return false;
        String extra=longName.startsWith(shortName)?longName.substring(shortName.length()):longName.substring(0,longName.length()-shortName.length());
        return !extra.matches("(?:[0-9]+|[ivx]+)")&&!extra.matches(".*(?:remake|remaster|edition|definitive|deluxe|anniversary|hd|dx).*");
    }
    private static void addReferences(JSONArray result,JSONArray incoming) throws JSONException {
        if(incoming==null)return;
        for(int i=0;i<incoming.length();i++){
            JSONObject ref=incoming.optJSONObject(i);if(ref==null)continue;
            boolean seen=false;
            for(int j=0;j<result.length();j++)if(result.getJSONObject(j).optString("url").equals(ref.optString("url")))seen=true;
            if(!seen)result.put(ref);
        }
    }
}
