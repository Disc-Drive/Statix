package app.modport;

import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsProvider;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.Assert.*;

/** Runs the actual SAF installer against a sandboxed Android document provider. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class InstallerTest {
    Context context;
    ModStore store;
    Installer installer;
    SandboxProvider provider;
    Uri tree = Uri.parse("content://app.modport.test/tree/root");

    @Before public void setup() throws Exception {
        context = RuntimeEnvironment.getApplication();
        // Robolectric app files and the provider live in this test's temporary sandbox.
        new File(context.getFilesDir(),"modport.json").delete();
        new File(context.getFilesDir(),"modport.json.bak").delete();
        provider = new SandboxProvider();
        ProviderInfo info = new ProviderInfo();
        info.authority = "app.modport.test"; info.exported=true; info.grantUriPermissions=true;
        info.readPermission="android.permission.MANAGE_DOCUMENTS";
        info.writePermission="android.permission.MANAGE_DOCUMENTS";
        provider.attachInfo(context,info);
        ShadowContentResolver.registerProviderInternal(info.authority,provider);
        store = new ModStore(context);
        installer = new Installer(context.getContentResolver(),store);
    }

    JSONObject mod(String... paths) throws Exception {
        String id = UUID.randomUUID().toString();
        File archive = new File(store.packages,id+".zip");
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(archive))) {
            for(String path:paths) {
                out.putNextEntry(new ZipEntry(path));out.write(("payload:"+path).getBytes("UTF-8"));out.closeEntry();
            }
        }
        JSONObject mod = new JSONObject().put("id",id).put("title","Test mod")
                .put("gamePackage","com.example.game").put("archive",archive.getName());
        store.putMod(mod);return mod;
    }
    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.UTF_8);
    }
    private static void write(File file,String value) throws IOException {
        Files.write(file.toPath(),value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test public void installsVerifiesAndUninstallsFiles() throws Exception {
        JSONObject mod=mod("mods/config.txt","textures/color.txt");
        installer.install(mod,tree,p->{});
        assertEquals("payload:mods/config.txt",read(new File(provider.root,"mods/config.txt")));
        JSONObject record=store.install(mod.getString("id"));
        assertEquals("installed",record.getString("status"));
        assertEquals(2,record.getJSONArray("files").length());
        assertTrue(record.getJSONArray("files").getJSONObject(0).getBoolean("complete"));
        installer.uninstall(record,p->{});
        assertFalse(new File(provider.root,"mods/config.txt").exists());
        assertFalse(new File(provider.root,"textures/color.txt").exists());
        assertNull(store.install(mod.getString("id")));
    }

    @Test public void conflictsNeverOverwriteOriginals() throws Exception {
        File original=new File(provider.root,"config.txt");
        write(original,"precious original");
        JSONObject mod=mod("config.txt","another.txt");
        try{installer.install(mod,tree,p->{});fail("Expected conflict");}
        catch(IOException expected){assertTrue(expected.getMessage().contains("Already exists"));}
        assertEquals("precious original",read(original));
        assertFalse(new File(provider.root,"another.txt").exists());
        assertNull(store.install(mod.getString("id")));
    }

    @Test public void uninstallPreservesChangedFilesAndReceipt() throws Exception {
        JSONObject mod=mod("config.txt","unchanged.txt");
        installer.install(mod,tree,p->{});
        write(new File(provider.root,"config.txt"),"player edits");
        String result=installer.uninstall(store.install(mod.getString("id")),p->{});
        assertTrue(result.contains("Preserved 1"));
        assertEquals("player edits",read(new File(provider.root,"config.txt")));
        assertFalse(new File(provider.root,"unchanged.txt").exists());
        assertEquals("cleanup required",store.install(mod.getString("id")).getString("status"));
        assertEquals(1,store.install(mod.getString("id")).getJSONArray("files").length());
    }

    @Test public void interruptedWritesKeepCleanupReceipt() throws Exception {
        JSONObject mod=mod("first.txt","fail.txt");
        provider.failWrites=true;
        try{installer.install(mod,tree,p->{});fail("Expected provider write failure");}
        catch(IOException expected){assertTrue(expected.getMessage().contains("Installation stopped"));}
        JSONObject record=store.install(mod.getString("id"));
        assertEquals("incomplete",record.getString("status"));
        assertEquals(2,record.getJSONArray("files").length());
        provider.failWrites=false;
        installer.uninstall(record,p->{});
        assertFalse(new File(provider.root,"first.txt").exists());
        assertTrue(new File(provider.root,"fail.txt").exists()); // Partial content is never deleted blindly.
        assertNotNull(store.install(mod.getString("id")));
    }

    @Test public void protectedAndroidDataIsRejected() throws Exception {
        JSONObject mod=mod("a.txt");
        Uri forbidden=Uri.parse("content://app.modport.test/tree/primary%3AAndroid%2Fdata");
        try{installer.install(mod,forbidden,p->{});fail("Expected protected folder rejection");}
        catch(IOException expected){assertTrue(expected.getMessage().contains("Android protects"));}
        assertNull(store.install(mod.getString("id")));
    }

    @Test public void stateSurvivesReopening() throws Exception {
        JSONObject mod=mod("config.txt");
        installer.install(mod,tree,p->{});
        ModStore reopened=new ModStore(context);
        assertEquals("installed",reopened.install(mod.getString("id")).getString("status"));
        assertNotNull(reopened.mod(mod.getString("id")));
    }

    @Test public void nativeMainScreenOpensWithoutNetworkOrGames() {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(activity.findViewById(android.R.id.content));
        assertEquals("app.modport",activity.getPackageName());
    }

    public static class SandboxProvider extends DocumentsProvider {
        File root; boolean failWrites;
        @Override public boolean onCreate() {
            try{root=Files.createTempDirectory("modport-provider-").toFile();return true;}
            catch(IOException e){throw new RuntimeException(e);}
        }
        File file(String id) throws FileNotFoundException {
            if(!id.equals("root")&&!id.startsWith("root/")) throw new FileNotFoundException(id);
            return id.equals("root")?root:new File(root,id.substring(5));
        }
        String id(File f) {return f.equals(root)?"root":"root/"+root.toPath().relativize(f.toPath()).toString();}
        static final String[] COLS={
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_FLAGS};
        void add(MatrixCursor c,File f) {
            MatrixCursor.RowBuilder row=c.newRow();
            for(String column:c.getColumnNames()) {
                if(column.equals(COLS[0]))row.add(id(f));
                else if(column.equals(COLS[1]))row.add(f.getName());
                else if(column.equals(COLS[2]))row.add(f.isDirectory()?DocumentsContract.Document.MIME_TYPE_DIR:"application/octet-stream");
                else if(column.equals(COLS[3]))row.add(DocumentsContract.Document.FLAG_SUPPORTS_WRITE|
                        DocumentsContract.Document.FLAG_SUPPORTS_DELETE|DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE);
                else row.add(null);
            }
        }
        @Override public Cursor queryRoots(String[] projection) {return new MatrixCursor(new String[]{DocumentsContract.Root.COLUMN_ROOT_ID});}
        @Override public Cursor queryDocument(String documentId,String[] projection) throws FileNotFoundException {
            MatrixCursor c=new MatrixCursor(projection==null?COLS:projection);File f=file(documentId);
            if(!f.exists())throw new FileNotFoundException(documentId);add(c,f);return c;
        }
        @Override public Cursor queryChildDocuments(String parent,String[] projection,String sort) throws FileNotFoundException {
            MatrixCursor c=new MatrixCursor(projection==null?COLS:projection);File[] children=file(parent).listFiles();
            if(children==null)throw new FileNotFoundException(parent);
            for(File f:children)add(c,f);return c;
        }
        @Override public String createDocument(String parent,String mime,String display) throws FileNotFoundException {
            File f=new File(file(parent),display);
            try {
                boolean ok=mime.equals(DocumentsContract.Document.MIME_TYPE_DIR)?f.mkdir():f.createNewFile();
                if(!ok)throw new IOException("Already exists");return id(f);
            } catch(IOException e){throw new FileNotFoundException(e.getMessage());}
        }
        @Override public void deleteDocument(String documentId) throws FileNotFoundException {
            if(!file(documentId).delete())throw new FileNotFoundException("Could not delete");
        }
        @Override public boolean isChildDocument(String parent,String child) {return child.startsWith(parent+"/");}
        @Override public ParcelFileDescriptor openDocument(String documentId,String mode,CancellationSignal signal) throws FileNotFoundException {
            if(failWrites&&documentId.endsWith("fail.txt")&&mode.contains("w"))throw new FileNotFoundException("Simulated write denial");
            return ParcelFileDescriptor.open(file(documentId),ParcelFileDescriptor.parseMode(mode));
        }
    }
}
