package app.modport;

import android.app.DownloadManager;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** System-managed APK downloads, separate from ZIP mod installation. */
final class RecompDownloads {
    private final Context context;
    private final ModStore store;
    private final DownloadManager manager;
    RecompDownloads(Context context,ModStore store) {
        this.context=context;this.store=store;manager=(DownloadManager)context.getSystemService(Context.DOWNLOAD_SERVICE);
    }
    JSONObject existing(JSONObject entry) {
        for(int i=0;i<store.recompDownloads().length();i++) {
            JSONObject record=store.recompDownloads().optJSONObject(i);
            if(entry.optString("sha256").equals(record.optString("sha256")))return record;
        }
        return null;
    }
    void enqueue(JSONObject entry) throws Exception {
        if(existing(entry)!=null)throw new IOException("This release is already in Downloads.");
        if(!RecompCatalog.validRelease(entry.getString("repo"),entry.getString("url")))
            throw new IOException("Not an author’s GitHub release URL.");
        String incompatible=RecompCatalog.incompatibility(entry,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
        if(!incompatible.isEmpty())throw new IOException(incompatible);
        String hash=entry.getString("sha256");
        if(!hash.matches("[a-f0-9]{64}"))throw new IOException("Release checksum is missing.");
        File directory=context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if(directory==null)throw new IOException("Download storage is unavailable.");
        long size=entry.optLong("size",-1);
        if(size>0&&directory.getUsableSpace()<size+20L*1024*1024)throw new IOException("Not enough storage for this APK.");
        DownloadManager.Request request=new DownloadManager.Request(Uri.parse(entry.getString("url")));
        request.setTitle(entry.getString("name")+" "+entry.optString("version"));
        request.setMimeType("application/vnd.android.package-archive");
        request.setDescription(entry.getString("repo"));
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setDestinationInExternalFilesDir(context,Environment.DIRECTORY_DOWNLOADS,hash+".apk");
        long id=manager.enqueue(request);
        JSONObject record=new JSONObject(entry.toString()).put("downloadId",id).put("autoInstall","pending");
        Object declined=store.state.opt("installPermissionDeclined");
        int index=store.recompDownloads().length();
        try {store.recompDownloads().put(record);store.state.put("installPermissionDeclined",false);store.save();}
        catch(Exception e){
            store.recompDownloads().remove(index);
            if(declined==null)store.state.remove("installPermissionDeclined");else store.state.put("installPermissionDeclined",declined);
            manager.remove(id);throw e;
        }
    }
    void resolveRelease(JSONObject entry) throws Exception {
        JSONObject resolved=ReleaseDiscovery.resolve(entry),previous=new JSONObject(entry.toString());
        try{
            Iterator<String> keys=resolved.keys();while(keys.hasNext()){String key=keys.next();entry.put(key,resolved.get(key));}
            store.save();
        }catch(Exception error){
            List<String> keys=new ArrayList<>();entry.keys().forEachRemaining(keys::add);for(String key:keys)entry.remove(key);
            Iterator<String> old=previous.keys();while(old.hasNext()){String key=old.next();entry.put(key,previous.get(key));}
            throw error;
        }
    }
    static final class Status {
        int code;long downloaded,total;String label;
        Status(int code,String label,long downloaded,long total){this.code=code;this.label=label;this.downloaded=downloaded;this.total=total;}
    }
    boolean isInstalled(JSONObject record){
        String pkg=record.optString("package");if(pkg.isEmpty())return false;
        try{
            PackageInfo info=context.getPackageManager().getPackageInfo(pkg,Build.VERSION.SDK_INT>=28?
                    PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES);
            String signer=record.optString("signer");if(signer.isEmpty())return true;
            Signature[] signatures=Build.VERSION.SDK_INT>=28&&info.signingInfo!=null?
                    (info.signingInfo.hasMultipleSigners()?info.signingInfo.getApkContentsSigners():info.signingInfo.getSigningCertificateHistory()):info.signatures;
            if(signatures!=null)for(Signature signature:signatures)
                if(signer.equalsIgnoreCase(ArchiveInspector.hex(MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()))))return true;
        }catch(Exception unavailable){}
        return false;
    }
    boolean hasDownloadedUpdate(JSONObject record){
        if(!isInstalled(record))return false;
        try{
            File directory=context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);if(directory==null)return false;
            PackageInfo target=context.getPackageManager().getPackageArchiveInfo(new File(directory,record.getString("sha256")+".apk").getPath(),0);
            PackageInfo installed=context.getPackageManager().getPackageInfo(record.getString("package"),0);
            if(target==null||!installed.packageName.equals(target.packageName))return false;
            return Build.VERSION.SDK_INT>=28?target.getLongVersionCode()>installed.getLongVersionCode():target.versionCode>installed.versionCode;
        }catch(Exception unavailable){return false;}
    }
    Status status(JSONObject record) {
        try(Cursor c=manager.query(new DownloadManager.Query().setFilterById(record.optLong("downloadId")))) {
            if(c==null||!c.moveToFirst())return new Status(DownloadManager.STATUS_FAILED,"Download unavailable",0,0);
            int status=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            long downloaded=c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
            long total=c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
            int reason=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
            String text=status==DownloadManager.STATUS_SUCCESSFUL?"Downloaded":
                    status==DownloadManager.STATUS_FAILED?"Failed ("+reason+")":
                    status==DownloadManager.STATUS_PAUSED?"Paused · waiting for network or storage":
                    status==DownloadManager.STATUS_PENDING?"Queued":"Downloading";
            return new Status(status,text,downloaded,total);
        }catch(Exception error){return new Status(DownloadManager.STATUS_FAILED,"Download manager unavailable",0,0);}
    }
    Uri verify(JSONObject record) throws Exception {
        if(status(record).code!=DownloadManager.STATUS_SUCCESSFUL)throw new IOException("Download has not finished.");
        File file=new File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),record.getString("sha256")+".apk");
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)) {
            byte[] buffer=new byte[65536];int n;
            while((n=in.read(buffer))!=-1)digest.update(buffer,0,n);
        }
        if(!ArchiveInspector.hex(digest.digest()).equals(record.getString("sha256")))
            throw new IOException("Checksum mismatch. Remove this download and try again.");
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo info=context.getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(),flags);
        if(info==null)throw new IOException("The downloaded file is not a readable Android APK.");
        String expected=record.optString("package");
        if(!expected.isEmpty()&&!expected.equals(info.packageName))throw new IOException("APK package does not match the catalog.");
        String signer=record.optString("signer");
        if(!signer.isEmpty()) {
            Signature[] signatures=Build.VERSION.SDK_INT>=28&&info.signingInfo!=null?
                    info.signingInfo.getApkContentsSigners():info.signatures;
            boolean matches=false;
            if(signatures!=null)for(Signature signature:signatures) {
                String actual=ArchiveInspector.hex(MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()));
                if(actual.equals(signer.toLowerCase(Locale.ROOT)))matches=true;
            }
            if(!matches)throw new IOException("APK signer does not match the catalog.");
        }
        Uri uri=manager.getUriForDownloadedFile(record.getLong("downloadId"));
        if(uri==null)throw new IOException("Downloaded APK is unavailable.");
        // Some author catalogs omit the package. Keep the verified APK identity
        // so installed ports without Android's game-category flag reach Home.
        if(expected.isEmpty()&&info.packageName!=null&&!info.packageName.isEmpty()){
            record.put("package",info.packageName);
            try{store.save();}catch(Exception error){record.put("package",expected);throw error;}
        }
        return uri;
    }
    void remove(JSONObject record) throws Exception {
        manager.remove(record.getLong("downloadId"));
        for(int i=store.recompDownloads().length()-1;i>=0;i--)
            if(store.recompDownloads().getJSONObject(i).optLong("downloadId")==record.optLong("downloadId"))
                store.recompDownloads().remove(i);
        store.save();
    }
}
