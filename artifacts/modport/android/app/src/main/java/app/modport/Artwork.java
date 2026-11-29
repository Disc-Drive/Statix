package app.modport;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.util.*;
import android.widget.ImageView;
import org.json.JSONObject;
import java.io.*;
import java.lang.ref.WeakReference;
import java.net.URL;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Optional catalog artwork, fetched off the UI thread into a bounded disposable cache. */
final class Artwork {
    private static final long DISK_LIMIT=64L*1024*1024;
    private static final ExecutorService POOL=Executors.newFixedThreadPool(3);
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final LruCache<String,Bitmap> MEMORY=new LruCache<String,Bitmap>(16*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private static final Map<ImageView,String> BINDINGS=new WeakHashMap<>();
    private static final Map<ImageView,String> KINDS=new WeakHashMap<>();
    private static final Map<ImageView,String> FALLBACKS=new WeakHashMap<>();
    private static final Map<String,List<WeakReference<ImageView>>> PENDING=new HashMap<>();
    private static final Set<String> HOSTS=new HashSet<>(Arrays.asList(
            "cdn2.steamgriddb.com","cdn.steamgriddb.com","images.igdb.com",
            "files.recompa.app","github.com","raw.githubusercontent.com","pokesurvivor.io"));

    static String source(JSONObject entry,String kind) {
        JSONObject art=entry.optJSONObject("art");
        if(art==null)return "";
        String[] candidates="logo".equals(kind)?new String[]{"logo"}:"hero".equals(kind)?new String[]{"hero","cover","igdb_cover"}:
                new String[]{"igdb_cover","cover"};
        for(String candidate:candidates) {
            String url=art.optString(candidate,"");
            if(validUrl(url))return url;
        }
        return "";
    }
    private static final class MissingCover extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final String initial;
        MissingCover(String name){
            String title=name.trim();
            initial=title.isEmpty()?"?":title.substring(0,title.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT);
        }
        @Override public int getIntrinsicWidth(){return 200;}
        @Override public int getIntrinsicHeight(){return 300;}
        @Override public void draw(android.graphics.Canvas canvas){
            android.graphics.Rect bounds=getBounds();
            paint.setColor(android.graphics.Color.rgb(24,31,44));canvas.drawRect(bounds,paint);
            paint.setColor(android.graphics.Color.rgb(95,110,132));paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            paint.setTextSize(Math.min(bounds.width(),bounds.height())*0.34f);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
            canvas.drawText(initial,bounds.exactCenterX(),bounds.exactCenterY()-(paint.ascent()+paint.descent())/2,paint);
        }
        @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
        @Override public void setColorFilter(android.graphics.ColorFilter filter){paint.setColorFilter(filter);}
        @Override public int getOpacity(){return android.graphics.PixelFormat.OPAQUE;}
    }
    static boolean validUrl(String raw) {
        try {
            URL url=ModRepository.https(raw);
            return url.getPort()==-1&&HOSTS.contains(url.getHost().toLowerCase(Locale.ROOT));
        }catch(Exception unavailable){return false;}
    }
    static File cacheFile(Context context,String url) throws Exception {
        String hash=ArchiveInspector.hex(MessageDigest.getInstance("SHA-256").digest(url.getBytes("UTF-8")));
        return new File(new File(context.getCacheDir(),"artwork"),hash+".image");
    }
    static void bind(ImageView image,JSONObject entry,String kind) {
        String url=source(entry,kind);KINDS.put(image,kind);FALLBACKS.remove(image);
        JSONObject art=entry.optJSONObject("art");
        String alternate=art==null?"":art.optString("cover");
        if("cover".equals(kind)&&validUrl(alternate)&&!alternate.equals(url))FALLBACKS.put(image,alternate);
        image.setImageDrawable("logo".equals(kind)?null:new MissingCover(entry.optString("name","?")));
        image.setContentDescription(entry.optString("name","Game")+" artwork");
        loadSource(image,url,kind);
    }
    private static void loadSource(ImageView image,String url,String kind) {
        BINDINGS.put(image,url);
        if(url.isEmpty())return;
        Bitmap bitmap=MEMORY.get(url);
        if(bitmap!=null){showBitmap(image,bitmap,kind);return;}
        WeakReference<ImageView> ref=new WeakReference<>(image);
        List<WeakReference<ImageView>> pending=PENDING.get(url);
        if(pending!=null){pending.add(ref);return;}
        List<WeakReference<ImageView>> waiters=new ArrayList<>();waiters.add(ref);PENDING.put(url,waiters);
        Context app=image.getContext().getApplicationContext();
        POOL.execute(()->{
            Bitmap decoded=null;
            try {
                File file=cacheFile(app,url);
                if(!file.isFile()) {
                    File directory=file.getParentFile();
                    if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Could not create artwork cache");
                    File temporary=File.createTempFile("art-",".part",directory);
                    try {
                        fetchImage(url,temporary);
                        if(!temporary.renameTo(file))throw new IOException("Could not save artwork");
                    }finally{temporary.delete();}
                    prune(directory);
                }
                BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(file.getPath(),options);
                if(options.outWidth<=0||options.outHeight<=0||options.outWidth>8192||options.outHeight>8192)
                    throw new IOException("Unsupported artwork dimensions");
                options.inSampleSize=1;
                int maximumDimension="hero".equals(kind)?1024:640;
                while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>maximumDimension)options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
                decoded=BitmapFactory.decodeFile(file.getPath(),options);
                if(decoded==null){file.delete();throw new IOException("Could not decode artwork");}
                file.setLastModified(System.currentTimeMillis());MEMORY.put(url,decoded);
            }catch(Exception e){Log.w("ModportArtwork","Artwork unavailable: "+e.getMessage());}
            Bitmap result=decoded;
            MAIN.post(()->{
                List<WeakReference<ImageView>> listeners=PENDING.remove(url);if(listeners==null)return;
                for(WeakReference<ImageView> listener:listeners) {
                    ImageView view=listener.get();
                    if(view!=null&&url.equals(BINDINGS.get(view))) {
                        showBitmap(view,result,KINDS.get(view));
                    }
                }
            });
        });
    }
    static boolean portrait(Bitmap bitmap){return bitmap.getHeight()>bitmap.getWidth();}
    private static void showBitmap(ImageView image,Bitmap bitmap,String kind){
        if(bitmap==null||("cover".equals(kind)&&!portrait(bitmap))){
            String alternate=FALLBACKS.remove(image);
            if(alternate!=null){loadSource(image,alternate,kind);return;}
            image.setContentDescription("cover".equals(kind)?"Portrait cover unavailable":"Artwork unavailable");return;
        }
        image.setImageBitmap(bitmap);
    }
    private static void fetchImage(String raw,File destination) throws Exception {
        URL current=ModRepository.https(raw);
        for(int redirect=0;redirect<5;redirect++) {
            if(!validUrl(current.toString()))throw new IOException("Unsupported artwork host");
            javax.net.ssl.HttpsURLConnection connection=(javax.net.ssl.HttpsURLConnection)current.openConnection();
            connection.setConnectTimeout(10000);connection.setReadTimeout(10000);connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent","Modport/0.4.0");
            try {
                int code=connection.getResponseCode();
                if(code>=300&&code<400){
                    String location=connection.getHeaderField("Location");if(location==null)throw new IOException("Missing artwork redirect");
                    current=new URL(current,location);continue;
                }
                if(code!=200)throw new IOException("Artwork HTTP "+code);
                if(connection.getContentLengthLong()>6L*1024*1024)throw new IOException("Artwork too large");
                long total=0,deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(25);
                try(InputStream input=connection.getInputStream();OutputStream out=new FileOutputStream(destination)){
                    byte[] buffer=new byte[16384];int count;
                    while((count=input.read(buffer))!=-1){
                        total+=count;if(total>6L*1024*1024||System.nanoTime()>deadline)throw new IOException("Artwork transfer limit reached");
                        out.write(buffer,0,count);
                    }
                }
                return;
            }finally{connection.disconnect();}
        }
        throw new IOException("Too many artwork redirects");
    }
    private static synchronized void prune(File directory) {
        File[] files=directory.listFiles((dir,name)->name.endsWith(".image"));if(files==null)return;
        long bytes=0;for(File file:files)bytes+=file.length();
        if(bytes<=DISK_LIMIT)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));
        for(File file:files){long length=file.length();if(file.delete())bytes-=length;if(bytes<=DISK_LIMIT)break;}
    }
}
