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
    private static final Map<String,List<WeakReference<ImageView>>> PENDING=new HashMap<>();
    private static final Set<Runnable> OBSERVERS=new HashSet<>();
    private static final Set<String> HOSTS=new HashSet<>(Arrays.asList(
            "cdn2.steamgriddb.com","cdn.steamgriddb.com","images.igdb.com",
            "files.recompa.app","github.com","raw.githubusercontent.com","pokesurvivor.io",
            "www.video-games-museum.com","upload.wikimedia.org"));

    static String source(JSONObject entry,String kind) {
        String url=EnglishCatalog.artwork(entry,kind);
        return validUrl(url)?url:"";
    }
    static boolean available(Context context,JSONObject entry){
        migrateHealth(context);
        String url=source(entry,"cover");
        return !url.isEmpty()&&!context.getSharedPreferences("artwork_health",0)
                .getStringSet("failed",Collections.emptySet()).contains(url);
    }
    private static void migrateHealth(Context context){
        android.content.SharedPreferences prefs=context.getSharedPreferences("artwork_health",0);
        if(prefs.getInt("healthVersion",0)<2)prefs.edit().putInt("healthVersion",2).remove("failed").apply();
    }
    static void resetFailures(Context context){
        context.getSharedPreferences("artwork_health",0).edit().putInt("healthVersion",2).remove("failed").apply();
        for(Runnable callback:new ArrayList<>(OBSERVERS))callback.run();
    }
    static void observe(android.view.View owner,Runnable callback){
        owner.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(android.view.View v){OBSERVERS.add(callback);}
            public void onViewDetachedFromWindow(android.view.View v){OBSERVERS.remove(callback);}
        });
        if(owner.isAttachedToWindow())OBSERVERS.add(callback);
    }
    static void outcome(Context context,String url,boolean success){
        if(url.isEmpty())return;
        migrateHealth(context);
        android.content.SharedPreferences prefs=context.getSharedPreferences("artwork_health",0);
        Set<String> failed=new HashSet<>(prefs.getStringSet("failed",Collections.emptySet()));
        boolean changed=success?failed.remove(url):failed.add(url);
        if(!changed)return;
        prefs.edit().putStringSet("failed",failed).apply();
        for(Runnable callback:new ArrayList<>(OBSERVERS))callback.run();
    }
    private static final class MissingCover extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final String title;
        MissingCover(String name){
            title=name.trim().isEmpty()?"Game":EnglishCatalog.text(name.trim());
        }
        @Override public int getIntrinsicWidth(){return 200;}
        @Override public int getIntrinsicHeight(){return 300;}
        @Override public void draw(android.graphics.Canvas canvas){
            android.graphics.Rect bounds=getBounds();
            paint.setShader(new LinearGradient(0,bounds.top,bounds.right,bounds.bottom,
                    Color.rgb(28,43,61),Color.rgb(10,16,24),Shader.TileMode.CLAMP));
            canvas.drawRect(bounds,paint);paint.setShader(null);
            int padding=Math.max(8,Math.round(bounds.width()*.09f));
            paint.setColor(Color.rgb(255,126,58));paint.setTextSize(bounds.width()*.052f);
            paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            canvas.drawText("STATIX",bounds.left+padding,bounds.top+padding*2,paint);
            paint.setStrokeWidth(2);canvas.drawLine(bounds.left+padding,bounds.top+bounds.height()*.45f,
                    bounds.left+padding*3,bounds.top+bounds.height()*.45f,paint);
            android.text.TextPaint text=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            text.setColor(Color.rgb(242,244,240));text.setTypeface(paint.getTypeface());text.setTextSize(bounds.width()*.085f);
            android.text.StaticLayout layout=android.text.StaticLayout.Builder.obtain(title,0,title.length(),text,
                    Math.max(1,bounds.width()-padding*2)).setMaxLines(6)
                    .setEllipsize(android.text.TextUtils.TruncateAt.END).setIncludePad(false).build();
            canvas.save();canvas.translate(bounds.left+padding,bounds.top+bounds.height()*.5f);layout.draw(canvas);canvas.restore();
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
        String url=source(entry,kind);KINDS.put(image,kind);
        image.setImageDrawable("logo".equals(kind)?null:new MissingCover(entry.optString("name","?")));
        image.setContentDescription(entry.optString("name","Game")+" artwork");
        loadSource(image,url,kind);
    }
    static void loadSource(ImageView image,String url,String kind) {
        BINDINGS.put(image,url);
        if(url.isEmpty())return;
        Bitmap bitmap=MEMORY.get(url);
        if(bitmap!=null){outcome(image.getContext(),url,true);showBitmap(image,bitmap,kind);return;}
        WeakReference<ImageView> ref=new WeakReference<>(image);
        List<WeakReference<ImageView>> pending=PENDING.get(url);
        if(pending!=null){pending.add(ref);return;}
        List<WeakReference<ImageView>> waiters=new ArrayList<>();waiters.add(ref);PENDING.put(url,waiters);
        Context app=image.getContext().getApplicationContext();
        POOL.execute(()->{
            Bitmap decoded=null;
            boolean broken=false;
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
                if(options.outWidth<=0||options.outHeight<=0||options.outWidth>8192||options.outHeight>8192){
                    file.delete();
                    throw new BrokenImage("Unsupported artwork dimensions");
                }
                options.inSampleSize=1;
                int maximumDimension=1024;
                while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>maximumDimension)options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
                decoded=BitmapFactory.decodeFile(file.getPath(),options);
                if(decoded==null){file.delete();throw new BrokenImage("Could not decode artwork");}
                file.setLastModified(System.currentTimeMillis());MEMORY.put(url,decoded);
            }catch(Exception e){broken=e instanceof BrokenImage;Log.w("ModportArtwork","Artwork unavailable: "+e.getMessage());}
            Bitmap result=decoded;
            boolean confirmedBroken=broken;
            MAIN.post(()->{
                if(result!=null||confirmedBroken)outcome(app,url,result!=null);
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
    static final class BrokenImage extends IOException{BrokenImage(String message){super(message);}}
    static boolean permanentlyMissing(int status){return status==404||status==410;}
    static boolean portrait(Bitmap bitmap){return bitmap.getHeight()>bitmap.getWidth();}
    private static void showBitmap(ImageView image,Bitmap bitmap,String kind){
        if(bitmap==null){
            image.setContentDescription("cover".equals(kind)?"Portrait cover unavailable":"Artwork unavailable");return;
        }
        // Never crop a cover, regardless of its source shape or its viewport height.
        if("cover".equals(kind)&&image.getScaleType()!=ImageView.ScaleType.FIT_START)
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImageBitmap(bitmap);
    }
    private static void fetchImage(String raw,File destination) throws Exception {
        URL current=ModRepository.https(raw);
        for(int redirect=0;redirect<5;redirect++) {
            if(!validUrl(current.toString()))throw new IOException("Unsupported artwork host");
            javax.net.ssl.HttpsURLConnection connection=(javax.net.ssl.HttpsURLConnection)current.openConnection();
            connection.setConnectTimeout(10000);connection.setReadTimeout(10000);connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent","Statix/0.8.7 Android artwork client");
            connection.setRequestProperty("Accept","image/*");
            try {
                int code=connection.getResponseCode();
                if(code>=300&&code<400){
                    String location=connection.getHeaderField("Location");if(location==null)throw new IOException("Missing artwork redirect");
                    current=new URL(current,location);continue;
                }
                if(permanentlyMissing(code))throw new BrokenImage("Artwork HTTP "+code);
                if(code!=200)throw new IOException("Artwork temporarily unavailable (HTTP "+code+")");
                String mime=connection.getContentType();
                if(mime!=null&&(mime.toLowerCase(Locale.ROOT).startsWith("text/")||mime.contains("application/json")))
                    throw new IOException("Artwork server returned a temporary non-image response");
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
