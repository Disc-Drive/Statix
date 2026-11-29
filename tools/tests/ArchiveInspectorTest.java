package app.modport;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** JVM tests exercise the exact validator shipped in the APK. */
public final class ArchiveInspectorTest {
    static int passed = 0;
    static File archive(String... paths) throws Exception {
        File f = File.createTempFile("modport-test-", ".zip"); f.deleteOnExit();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(f))) {
            for (String path : paths) {
                out.putNextEntry(new ZipEntry(path));
                if (!path.endsWith("/")) out.write("test mod data".getBytes("UTF-8"));
                out.closeEntry();
            }
        }
        return f;
    }
    static void rejected(String name, String... paths) throws Exception {
        File f = archive(paths);
        try { ArchiveInspector.inspect(f); throw new AssertionError("Accepted " + name); }
        catch (IOException expected) { passed++; System.out.println("PASS rejects " + name); }
    }
    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        passed++; System.out.println("PASS " + message);
    }
    public static void main(String[] args) throws Exception {
        List<ArchiveInspector.Entry> good = ArchiveInspector.inspect(archive("textures/", "textures/color.txt", "config.json"));
        check(good.size() == 2, "regular nested overlay");
        check(good.get(0).size == 13, "actual expanded byte count");
        check(good.get(0).sha256.equals(ArchiveInspector.hash(new ByteArrayInputStream("test mod data".getBytes("UTF-8")))),
                "per-file SHA-256 matches");
        rejected("parent traversal", "../saves.dat");
        rejected("nested traversal", "textures/../../saves.dat");
        rejected("absolute paths", "/data/saves.dat");
        rejected("Windows paths", "C:\\games\\save.dat");
        rejected("backslash traversal", "textures\\..\\saves.dat");
        rejected("case-insensitive duplicates", "config.json", "CONFIG.json");
        rejected("file blocks directory", "textures", "textures/color.txt");
        rejected("directory blocks file", "textures/color.txt", "textures");
        rejected("explicit directory blocks file", "textures/sub/", "textures");
        rejected("explicit directory inside file", "textures", "textures/sub/");
        rejected("empty archive");
        rejected("directory-only archive", "textures/");
        rejected("APK executable", "payload.apk");
        rejected("native executable", "lib/payload.so");
        rejected("shell executable", "setup.sh");
        rejected("DEX executable", "classes.dex");
        rejected("control characters", "a\nb.txt");
        rejected("trailing spaces", "textures /a.txt");
        rejected("trailing dot", "textures./a.txt");
        rejected("empty path segment", "textures//a.txt");
        String[] tooMany = new String[ArchiveInspector.MAX_FILES + 1];
        for (int i = 0; i < tooMany.length; i++) tooMany[i] = "file-" + i;
        rejected("too many files", tooMany);
        File huge = File.createTempFile("modport-bomb-", ".zip"); huge.deleteOnExit();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(huge))) {
            out.putNextEntry(new ZipEntry("too-large.dat")); byte[] zero = new byte[1024 * 1024];
            for (int i = 0; i < 129; i++) out.write(zero);
            out.closeEntry();
        }
        try { ArchiveInspector.inspect(huge); throw new AssertionError("Accepted oversized file"); }
        catch (IOException expected) { passed++; System.out.println("PASS limits expanded ZIP size"); }
        File bad = File.createTempFile("modport-bad-", ".zip"); bad.deleteOnExit();
        Files.write(bad.toPath(), "this is not a ZIP".getBytes("UTF-8"));
        try { ArchiveInspector.inspect(bad); throw new AssertionError("Accepted non-ZIP"); }
        catch (IOException expected) { passed++; System.out.println("PASS rejects non-ZIP content"); }
        System.out.println("ALL " + passed + " CHECKS PASSED");
    }
}
