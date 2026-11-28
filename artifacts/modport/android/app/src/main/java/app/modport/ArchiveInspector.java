package app.modport;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Android-independent ZIP validation. No scripts or binary patch execution. */
public final class ArchiveInspector {
    public static final long MAX_TOTAL = 256L * 1024 * 1024;
    public static final long MAX_FILE = 128L * 1024 * 1024;
    public static final int MAX_FILES = 2000;

    public static final class Entry {
        public final String path;
        public final long size;
        public final String sha256;
        Entry(String path, long size, String sha256) {
            this.path = path; this.size = size; this.sha256 = sha256;
        }
    }

    public static String safePath(String path) throws IOException {
        if (path == null || path.isEmpty() || path.length() > 512 ||
            path.startsWith("/") || path.contains("\\") || path.contains(":"))
            throw new IOException("Unsafe archive path.");
        String[] parts = path.split("/", -1);
        if (parts.length > 24) throw new IOException("Archive folders are too deep.");
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..") ||
                part.length() > 160 || !part.equals(part.trim()) || part.endsWith("."))
                throw new IOException("Unsafe archive path: " + path);
            for (int i = 0; i < part.length(); i++)
                if (Character.isISOControl(part.charAt(i)))
                    throw new IOException("Archive filename contains control characters.");
        }
        String lower = path.toLowerCase(Locale.ROOT);
        for (String suffix : new String[]{".apk", ".apks", ".xapk", ".dex", ".jar",
                ".so", ".sh", ".bat", ".cmd", ".exe", ".com", ".msi"})
            if (lower.endsWith(suffix))
                throw new IOException("Executable mods are not supported: " + path);
        return path;
    }

    public static List<Entry> inspect(File zip) throws Exception {
        List<Entry> result = new ArrayList<>();
        Set<String> files = new HashSet<>(), directories = new HashSet<>();
        long total = 0;
        int members = 0;
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry ze;
            byte[] buffer = new byte[32768];
            while ((ze = in.getNextEntry()) != null) {
                if (++members > MAX_FILES * 3) throw new IOException("Too many archive entries.");
                String raw = ze.getName();
                String path = safePath(ze.isDirectory() && raw.endsWith("/") ?
                        raw.substring(0, raw.length() - 1) : raw);
                if (ze.isDirectory()) {
                    String key = path.toLowerCase(Locale.ROOT);
                    if (files.contains(key)) throw new IOException("File/folder name conflict.");
                    directories.add(key);
                    String parent = key;
                    while (parent.contains("/")) {
                        parent = parent.substring(0, parent.lastIndexOf('/'));
                        if (files.contains(parent)) throw new IOException("File/folder name conflict.");
                        directories.add(parent);
                    }
                    in.closeEntry();
                    continue;
                }
                String key = path.toLowerCase(Locale.ROOT);
                if (!files.add(key) || directories.contains(key))
                    throw new IOException("Duplicate or conflicting archive path: " + path);
                String[] parts = key.split("/");
                String parent = "";
                for (int i = 0; i < parts.length - 1; i++) {
                    parent += (i == 0 ? "" : "/") + parts[i];
                    if (files.contains(parent)) throw new IOException("File/folder name conflict.");
                    directories.add(parent);
                }
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                long size = 0;
                int n;
                while ((n = in.read(buffer)) != -1) {
                    size += n; total += n;
                    if (size > MAX_FILE || total > MAX_TOTAL)
                        throw new IOException("Archive exceeds the 256 MiB expanded / 128 MiB per-file limit.");
                    digest.update(buffer, 0, n);
                }
                result.add(new Entry(path, size, hex(digest.digest())));
                if (result.size() > MAX_FILES) throw new IOException("Too many files.");
                in.closeEntry();
            }
        }
        if (result.isEmpty()) throw new IOException("No installable files found in this ZIP.");
        return result;
    }

    public static String hash(InputStream in) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[32768];
        long total = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            total += n;
            if (total > MAX_TOTAL) throw new IOException("File exceeds the safety limit.");
            digest.update(buffer, 0, n);
        }
        return hex(digest.digest());
    }

    public static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 255));
        return out.toString();
    }
}
