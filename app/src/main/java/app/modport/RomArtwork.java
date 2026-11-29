package app.modport;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.util.AtomicFile;
import android.widget.ImageView;
import org.json.*;
import java.io.*;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Original-system English boxes, local companion images, or a user-selected cover. */
final class RomArtwork {
    private static final ExecutorService LOCAL=Executors.newFixedThreadPool(2);
    static String title(JSONObject rom){
        return rom.optString("name","ROM").replaceFirst("(?i)\\.[a-z0-9]{2,4}$","")
                .replaceAll("\\s*\\([^)]*\\)|\\s*\\[[^]]*\\]","").trim();
    }
    static String system(JSONObject rom){
        String declared=rom.optString("system");
        if(declared.contains("Disc ")||declared.contains("Archive")||declared.equals("GameCube / Wii")){
            String path=rom.optString("path").replace('\\','/');
            for(String part:path.split("/")){
                String id=CatalogMerge.platform(part);
                if(REPOS.containsKey(id))return id;
            }
            return "other";
        }
        if("SNES".equals(declared))return "snes";
        if(declared.contains("Genesis"))return "genesis";
        return CatalogMerge.platform(declared);
    }
    private static final Map<String,String> REPOS=new HashMap<>();
    static {
        REPOS.put("n64","Nintendo_-_Nintendo_64");REPOS.put("nes","Nintendo_-_Nintendo_Entertainment_System");
        REPOS.put("snes","Nintendo_-_Super_Nintendo_Entertainment_System");
        REPOS.put("gb","Nintendo_-_Game_Boy");REPOS.put("gbc","Nintendo_-_Game_Boy_Color");REPOS.put("gba","Nintendo_-_Game_Boy_Advance");
        REPOS.put("ds","Nintendo_-_Nintendo_DS");REPOS.put("3ds","Nintendo_-_Nintendo_3DS");
        REPOS.put("gamecube","Nintendo_-_GameCube");REPOS.put("wii","Nintendo_-_Wii");
        REPOS.put("ps1","Sony_-_PlayStation");REPOS.put("ps2","Sony_-_PlayStation_2");REPOS.put("psp","Sony_-_PlayStation_Portable");
        REPOS.put("xbox","Microsoft_-_Xbox");REPOS.put("genesis","Sega_-_Mega_Drive_-_Genesis");
        REPOS.put("mastersystem","Sega_-_Master_System_-_Mark_III");REPOS.put("gamegear","Sega_-_Game_Gear");
    }
    private static String nameKey(String name){
        name=name.replaceFirst("(?i),\\s*The\\s*-"," -").replaceFirst("(?i),\\s*The$","");
        return CatalogMerge.titleKey(name);
    }
    static JSONObject reviewed(JSONObject rom,JSONArray catalog){
        String system=system(rom),name=nameKey(title(rom));if("other".equals(system))return null;
        for(int i=0;i<catalog.length();i++){
            JSONObject entry=catalog.optJSONObject(i);if(entry==null)continue;
            if(system.equals(CatalogMerge.platform(entry.optString("platformId",entry.optString("platform"))))&&
                    name.equals(nameKey(entry.optString("name")))&&!Artwork.source(entry,"cover").isEmpty())return entry;
        }
        return null;
    }
    static String remote(JSONObject rom){
        String repo=REPOS.get(system(rom));if(repo==null)return "";
        String stem=rom.optString("name").replaceFirst("(?i)\\.[a-z0-9]{2,4}$","");
        // Never use a regional Japanese/Spanish cover just because it matches the file.
        if(!stem.matches(".*\\((?:USA|World|USA, Europe)\\).*"))stem=title(rom)+" (USA)";
        try{return "https://raw.githubusercontent.com/libretro-thumbnails/"+repo+"/master/Named_Boxarts/"+
                URLEncoder.encode(stem,"UTF-8").replace("+","%20")+".png";}catch(Exception impossible){return "";}
    }
    static File localFile(Context context,String romUri) throws Exception {
        String identity=RomScanner.identity(romUri);
        String hash=ArchiveInspector.hex(MessageDigest.getInstance("SHA-256").digest(identity.getBytes("UTF-8")));
        return new File(new File(context.getFilesDir(),"rom-covers"),hash+".png");
    }
    static void bind(ImageView image,JSONObject rom,JSONArray catalog){
        JSONObject approved=reviewed(rom,catalog);
        JSONObject placeholder=new JSONObject();try{placeholder.put("name",title(rom));}catch(JSONException impossible){throw new IllegalStateException(impossible);}
        Artwork.bind(image,placeholder,"cover");
        image.setContentDescription(title(rom)+" cover");
        try{
            File custom=localFile(image.getContext(),rom.getString("uri"));
            String companion=rom.optString("artworkUri");
            if(custom.isFile()||companion.startsWith("content://")){
                Context context=image.getContext().getApplicationContext();
                LOCAL.execute(()->{
                    Bitmap bitmap=null;
                    try(InputStream input=custom.isFile()?new FileInputStream(custom):context.getContentResolver().openInputStream(Uri.parse(companion))){
                        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n,total=0;
                        while((n=input.read(buffer))!=-1){if((total+=n)>6*1024*1024)throw new IOException("Cover is too large");bytes.write(buffer,0,n);}
                        bitmap=decode(bytes.toByteArray());
                    }catch(Exception unavailable){android.util.Log.w("StatixRomArt","Local cover unavailable");}
                    Bitmap result=bitmap;
                    new Handler(Looper.getMainLooper()).post(()->{if(result!=null)image.setImageBitmap(result);});
                });return;
            }
        }catch(Exception unavailable){android.util.Log.w("StatixRomArt","No local cover");}
        if(approved!=null)Artwork.bind(image,approved,"cover");
        else Artwork.loadSource(image,remote(rom),"cover");
    }
    private static Bitmap decode(byte[] bytes) throws IOException {
        BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        if(options.outWidth<=0||options.outHeight<=0||Math.max(options.outWidth,options.outHeight)>12000)throw new IOException("Choose a supported image");
        options.inSampleSize=1;while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1024)options.inSampleSize*=2;
        options.inJustDecodeBounds=false;Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        if(bitmap==null)throw new IOException("Could not read cover");return bitmap;
    }
    static void importCover(Context context,String romUri,Uri selected) throws Exception {
        byte[] bytes;
        try(InputStream input=context.getContentResolver().openInputStream(selected)){
            ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n,total=0;
            while((n=input.read(buffer))!=-1){if((total+=n)>6*1024*1024)throw new IOException("Choose an image smaller than 6 MiB");output.write(buffer,0,n);}
            bytes=output.toByteArray();
        }
        Bitmap bitmap=decode(bytes);File target=localFile(context,romUri);
        if(!target.getParentFile().isDirectory()&&!target.getParentFile().mkdirs())throw new IOException("Could not save cover");
        AtomicFile file=new AtomicFile(target);FileOutputStream output=file.startWrite();
        try{if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))throw new IOException("Could not save cover");file.finishWrite(output);}
        catch(Exception failed){file.failWrite(output);throw failed;}finally{bitmap.recycle();}
    }
}
