package app.modport;

import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.DocumentsProvider;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;
import org.robolectric.shadows.ShadowAlertDialog;
import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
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

    @Test public void scansNestedRomsReadOnlyAndLabelsArchives() throws Exception {
        File gba=new File(provider.root,"GBA");assertTrue(gba.mkdir());
        File rom=new File(gba,"Adventure.GBA");write(rom,"unchanged ROM bytes");
        write(new File(gba,"save.sav"),"precious save");
        write(new File(provider.root,"Disc.chd"),"disc bytes");
        write(new File(provider.root,"Unknown.zip"),"not opened or extracted");
        write(new File(provider.root,"notes.txt"),"ignore");
        JSONObject result=new RomScanner(context.getContentResolver()).scan(tree,p->{});
        assertEquals(3,result.getJSONArray("roms").length());
        assertEquals(1,result.getInt("archives"));
        assertEquals(2,result.getInt("folders"));
        assertFalse(result.getBoolean("limited"));
        assertEquals(0,result.getInt("warnings"));
        assertEquals(0,provider.openedDocuments);
        assertEquals(0,provider.createdDocuments);
        assertEquals(0,provider.deletedDocuments);
        assertEquals("unchanged ROM bytes",read(rom));
        assertEquals("precious save",read(new File(gba,"save.sav")));
        boolean found=false;
        for(int i=0;i<result.getJSONArray("roms").length();i++) {
            JSONObject item=result.getJSONArray("roms").getJSONObject(i);
            if(item.getString("name").equals("Adventure.GBA")) {
                found=true;assertEquals("Game Boy Advance",item.getString("system"));
                assertEquals("GBA/Adventure.GBA",item.getString("path"));
                assertEquals(rom.length(),item.getLong("size"));
            }
        }
        assertTrue(found);
    }

    @Test public void rescansReplaceCachedResultsAndPersist() throws Exception {
        File first=new File(provider.root,"first.nes");write(first,"rom1");
        RomScanner scanner=new RomScanner(context.getContentResolver());
        store.putRomRoot(scanner.scan(tree,p->{}));
        assertTrue(first.delete());write(new File(provider.root,"second.sfc"),"rom2");
        store.putRomRoot(scanner.scan(tree,p->{}));
        ModStore reopened=new ModStore(context);
        assertEquals(1,reopened.romRoots().length());
        JSONArray entries=reopened.romRoots().getJSONObject(0).getJSONArray("roms");
        assertEquals(1,entries.length());
        assertEquals("second.sfc",entries.getJSONObject(0).getString("name"));
    }

    @Test public void failedScanPreservesPreviousCache() throws Exception {
        write(new File(provider.root,"safe.gb"),"rom");
        RomScanner scanner=new RomScanner(context.getContentResolver());
        store.putRomRoot(scanner.scan(tree,p->{}));
        provider.denyQueries=true;
        try{store.putRomRoot(scanner.scan(tree,p->{}));fail("Expected revoked access error");}
        catch(Exception expected){assertEquals(1,store.romRoots().getJSONObject(0).getJSONArray("roms").length());}
        provider.denyQueries=false;
        assertEquals("rom",read(new File(provider.root,"safe.gb")));
    }

    @Test public void legacyStateGainsFeaturesWithoutLosingMods() throws Exception {
        JSONObject mod=mod("config.txt");
        JSONObject legacy=new JSONObject(store.state.toString());
        legacy.remove("dashboard");legacy.remove("romRoots");
        write(new File(context.getFilesDir(),"modport.json"),legacy.toString());
        ModStore migrated=new ModStore(context);
        assertNotNull(migrated.mod(mod.getString("id")));
        assertEquals(0,migrated.romRoots().length());
        for(String key:DashboardScreen.KEYS)assertTrue(migrated.featureVisible(key));
    }

    @Test public void dashboardSelectorSavesAndHidesSectionsAfterReopen() throws Exception {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("Home");
        ViewGroup root=activity.findViewById(android.R.id.content);
        assertNotNull(findText(root,"Manage emulators"));assertNull(findText(root,"ROM collection"));
        findText(root,"Customize dashboard").performClick();
        AlertDialog selector=ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        ListView list=selector.getListView();
        int emulators=java.util.Arrays.asList(DashboardScreen.KEYS).indexOf("emulators");
        assertTrue("The dialog must bind initial checked states before tapping",list.isItemChecked(emulators));
        list.performItemClick(list.getChildAt(emulators),emulators,list.getItemIdAtPosition(emulators));
        selector.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        java.util.concurrent.ExecutorService executor=org.robolectric.util.ReflectionHelpers.getField(activity,"worker");
        executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        ModStore reopened=new ModStore(context);
        assertFalse(reopened.featureVisible("emulators"));
        assertTrue(reopened.featureVisible("games"));
        assertNull(findText(activity.findViewById(android.R.id.content),"ROM collection"));
        assertNull(findText(activity.findViewById(android.R.id.content),"Manage emulators"));
        activity.finish();
    }

    @Test public void allHiddenDashboardStillOffersCustomizationAndRomNavigation() throws Exception {
        for(String key:DashboardScreen.KEYS)store.dashboard().put(key,false);
        store.save();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.navigate("Home");
        ViewGroup root=activity.findViewById(android.R.id.content);
        assertNotNull(findText(root,"Your dashboard is clear"));
        assertNotNull(findText(root,"Customize dashboard"));
        activity.navigate("Games");
        assertEquals("Home",activity.currentTab());
        activity.finish();
    }

    @Test public void romTypesAreConservativeAndOverlappingRootsDeduplicate() {
        assertNull(RomScanner.systemFor("save.sav"));
        assertNull(RomScanner.systemFor("game.apk"));
        assertEquals("Disc image / descriptor (system unconfirmed)",RomScanner.systemFor("game.ISO"));
        assertEquals("Archive (contents not inspected)",RomScanner.systemFor("pack.7z"));
        assertEquals(RomScanner.identity("content://app.modport.test/tree/root/document/root%2FGBA%2Fgame.gba"),
                RomScanner.identity("content://app.modport.test/tree/root%2FGBA/document/root%2FGBA%2Fgame.gba"));
    }

    private static TextView findText(View view,String text) {
        if(view instanceof TextView&&text.contentEquals(((TextView)view).getText()))return (TextView)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            TextView result=findText(((ViewGroup)view).getChildAt(i),text);if(result!=null)return result;
        }
        return null;
    }

    public static class SandboxProvider extends DocumentsProvider {
        File root; boolean failWrites,denyQueries;
        int openedDocuments,createdDocuments,deletedDocuments;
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
                else if(column.equals(DocumentsContract.Document.COLUMN_SIZE))row.add(f.isDirectory()?0:f.length());
                else row.add(null);
            }
        }
        @Override public Cursor queryRoots(String[] projection) {return new MatrixCursor(new String[]{DocumentsContract.Root.COLUMN_ROOT_ID});}
        @Override public Cursor queryDocument(String documentId,String[] projection) throws FileNotFoundException {
            if(denyQueries)throw new SecurityException("Read access revoked");
            MatrixCursor c=new MatrixCursor(projection==null?COLS:projection);File f=file(documentId);
            if(!f.exists())throw new FileNotFoundException(documentId);add(c,f);return c;
        }
        @Override public Cursor queryChildDocuments(String parent,String[] projection,String sort) throws FileNotFoundException {
            MatrixCursor c=new MatrixCursor(projection==null?COLS:projection);File[] children=file(parent).listFiles();
            if(children==null)throw new FileNotFoundException(parent);
            for(File f:children)add(c,f);return c;
        }
        @Override public String createDocument(String parent,String mime,String display) throws FileNotFoundException {
            createdDocuments++;
            File f=new File(file(parent),display);
            try {
                boolean ok=mime.equals(DocumentsContract.Document.MIME_TYPE_DIR)?f.mkdir():f.createNewFile();
                if(!ok)throw new IOException("Already exists");return id(f);
            } catch(IOException e){throw new FileNotFoundException(e.getMessage());}
        }
        @Override public void deleteDocument(String documentId) throws FileNotFoundException {
            deletedDocuments++;
            if(!file(documentId).delete())throw new FileNotFoundException("Could not delete");
        }
        @Override public boolean isChildDocument(String parent,String child) {return child.startsWith(parent+"/");}
        @Override public ParcelFileDescriptor openDocument(String documentId,String mode,CancellationSignal signal) throws FileNotFoundException {
            openedDocuments++;
            if(failWrites&&documentId.endsWith("fail.txt")&&mode.contains("w"))throw new FileNotFoundException("Simulated write denial");
            return ParcelFileDescriptor.open(file(documentId),ParcelFileDescriptor.parseMode(mode));
        }
    }
}
