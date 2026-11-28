package app.modport;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Additive ZIP overlays only. Existing files are never opened for writing. */
final class Installer {
    private static final String DIRECTORY = DocumentsContract.Document.MIME_TYPE_DIR;
    private final ContentResolver resolver;
    private final ModStore store;
    interface Progress { void update(String message); }

    Installer(ContentResolver resolver, ModStore store) {
        this.resolver = resolver; this.store = store;
    }

    private Uri root(Uri tree) throws Exception {
        String id = DocumentsContract.getTreeDocumentId(tree);
        String lower = id.toLowerCase(Locale.ROOT);
        if (lower.matches(".*(^|[:/])android/(data|obb)(/.*)?"))
            throw new IOException("Android protects Android/data and Android/obb. Choose a supported shared game mod folder instead.");
        Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, id);
        try (Cursor c = resolver.query(doc, new String[]{
                DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null)) {
            if (c == null || !c.moveToFirst() || !DIRECTORY.equals(c.getString(0)))
                throw new IOException("Choose a writable folder, not a file.");
        }
        return doc;
    }

    private Map<String, Uri> children(Uri directory) throws Exception {
        Map<String, Uri> children = new HashMap<>();
        Uri query = DocumentsContract.buildChildDocumentsUriUsingTree(directory,
                DocumentsContract.getDocumentId(directory));
        try (Cursor c = resolver.query(query, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null)) {
            if (c == null) throw new IOException("Folder provider did not return its contents.");
            while (c.moveToNext()) {
                String name = c.getString(1).toLowerCase(Locale.ROOT);
                if (children.put(name, DocumentsContract.buildDocumentUriUsingTree(directory,
                        c.getString(0))) != null)
                    throw new IOException("Destination has case-conflicting filenames. Choose a different folder.");
            }
        }
        return children;
    }

    private void requireDirectory(Uri uri) throws Exception {
        try (Cursor c = resolver.query(uri, new String[]{
                DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null)) {
            if (c == null || !c.moveToFirst() || !DIRECTORY.equals(c.getString(0)))
                throw new IOException("An existing file blocks a required folder.");
        }
    }

    private Uri created(Uri parent, String mime, String name) throws Exception {
        Uri uri = DocumentsContract.createDocument(resolver, parent, mime, name);
        if (uri == null) throw new IOException("Android could not create " + name);
        try (Cursor c = resolver.query(uri, new String[]{
                DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null)) {
            if (c == null || !c.moveToFirst() || !name.equals(c.getString(0))) {
                DocumentsContract.deleteDocument(resolver, uri);
                throw new IOException("The folder provider renamed a file. Installation stopped.");
            }
        }
        return uri;
    }

    private void checkConflicts(Uri root, List<ArchiveInspector.Entry> entries) throws Exception {
        for (ArchiveInspector.Entry entry : entries) {
            Uri current = root;
            String[] parts = entry.path.split("/");
            for (int i = 0; i < parts.length; i++) {
                Uri next = children(current).get(parts[i].toLowerCase(Locale.ROOT));
                if (next == null) break;
                if (i == parts.length - 1)
                    throw new IOException("Already exists: " + entry.path +
                            ". Nothing was overwritten. Remove the conflicting mod through its manager, or choose another folder.");
                requireDirectory(next); current = next;
            }
        }
    }

    void install(JSONObject mod, Uri tree, Progress progress) throws Exception {
        if (store.install(mod.getString("id")) != null)
            throw new IOException("This mod already has an installation record. Remove or clean it up first.");
        File archive = store.archive(mod);
        progress.update("Inspecting archive and checking destination…");
        List<ArchiveInspector.Entry> entries = ArchiveInspector.inspect(archive);
        Uri base = root(tree);
        checkConflicts(base, entries);
        JSONObject record = new JSONObject();
        JSONArray receipts = new JSONArray();
        record.put("modId", mod.getString("id")).put("title", mod.optString("title"));
        record.put("gamePackage", mod.optString("gamePackage")).put("tree", tree.toString());
        record.put("status", "installing").put("files", receipts);
        record.put("time", System.currentTimeMillis());
        store.installs().put(record); store.save();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(archive))) {
            ZipEntry ze; int index = 0;
            byte[] buffer = new byte[32768];
            while ((ze = in.getNextEntry()) != null) {
                if (ze.isDirectory()) { in.closeEntry(); continue; }
                ArchiveInspector.Entry expected = entries.get(index++);
                String path = ArchiveInspector.safePath(ze.getName());
                if (!expected.path.equals(path)) throw new IOException("Archive changed during installation.");
                progress.update("Writing " + index + "/" + entries.size() + ": " + path);
                Uri directory = base;
                String[] parts = path.split("/");
                for (int i = 0; i < parts.length - 1; i++) {
                    Uri next = children(directory).get(parts[i].toLowerCase(Locale.ROOT));
                    if (next == null) next = created(directory, DIRECTORY, parts[i]);
                    requireDirectory(next); directory = next;
                }
                String name = parts[parts.length - 1];
                if (children(directory).containsKey(name.toLowerCase(Locale.ROOT)))
                    throw new IOException("A destination file appeared while installing. Stopped without overwriting it.");
                Uri file = created(directory, "application/octet-stream", name);
                JSONObject receipt = new JSONObject().put("uri", file.toString())
                        .put("path", path).put("sha256", expected.sha256).put("complete", false);
                receipts.put(receipt); store.save();
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                long written = 0; int n;
                try (OutputStream out = resolver.openOutputStream(file, "wt")) {
                    if (out == null) throw new IOException("Could not open the new file.");
                    while ((n = in.read(buffer)) != -1) {
                        written += n;
                        if (written > expected.size) throw new IOException("Archive content changed.");
                        out.write(buffer, 0, n); digest.update(buffer, 0, n);
                    }
                    out.flush();
                }
                if (written != expected.size || !ArchiveInspector.hex(digest.digest()).equals(expected.sha256))
                    throw new IOException("Written content did not match the inspected ZIP.");
                // Verify the provider actually retained the expected bytes.
                try (InputStream verify = resolver.openInputStream(file)) {
                    if (verify == null || !ArchiveInspector.hash(verify).equals(expected.sha256))
                        throw new IOException("Destination verification failed for " + path);
                }
                receipt.put("complete", true); store.save(); in.closeEntry();
            }
            if (index != entries.size()) throw new IOException("Archive was truncated.");
            record.put("status", "installed"); store.save();
        } catch (Exception error) {
            record.put("status", "incomplete").put("error", error.getMessage());
            store.save();
            throw new IOException("Installation stopped: " + error.getMessage() +
                    "\nNo existing files were overwritten. See Library to clean up recorded files. Partially written files may require manual removal.", error);
        }
    }

    String uninstall(JSONObject record, Progress progress) throws Exception {
        JSONArray files = record.getJSONArray("files");
        JSONArray remaining = new JSONArray();
        int removed = 0;
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.getJSONObject(i);
            if (file.optBoolean("removed")) continue;
            progress.update("Checking " + file.optString("path"));
            Uri uri = Uri.parse(file.getString("uri"));
            try {
                String actual;
                try (InputStream in = resolver.openInputStream(uri)) {
                    if (in == null) throw new IOException("Cannot read this file.");
                    actual = ArchiveInspector.hash(in);
                }
                if (!actual.equals(file.getString("sha256"))) {
                    remaining.put(file); continue; // Never delete a changed or partial file.
                }
                if (!DocumentsContract.deleteDocument(resolver, uri)) {
                    remaining.put(file); continue;
                }
                file.put("removed", true); removed++;
                store.save(); // Persist immediately so interrupted cleanup can be retried.
            } catch (Exception e) {
                // Revoked permissions, missing documents, or changed providers are not proof of removal.
                remaining.put(file);
            }
        }
        if (remaining.length() == 0) {
            store.removeInstall(record);
            return "Removed " + removed + " mod files. Your original files were never overwritten. Empty folders may remain.";
        }
        record.put("files", remaining).put("status", "cleanup required"); store.save();
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < Math.min(8, remaining.length()); i++)
            names.append("\n• ").append(remaining.getJSONObject(i).optString("path"));
        return "Removed " + removed + " files. Preserved " + remaining.length() +
                " changed, partial, missing, or inaccessible files. Review them manually; the record is kept so you can retry." + names;
    }
}
