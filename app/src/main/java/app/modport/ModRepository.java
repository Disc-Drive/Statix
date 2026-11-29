package app.modport;

import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;

/** Explicit user-supplied public HTTPS feeds. No account, backend, or bundled fake listings. */
final class ModRepository {
    static URL https(String raw) throws Exception {
        URL url = new URL(raw);
        if (!url.getProtocol().equals("https") || url.getUserInfo() != null ||
                url.getHost().isEmpty() || raw.length() > 2048)
            throw new IOException("Use a public HTTPS URL without embedded credentials.");
        return url;
    }

    static String transfer(String raw, OutputStream out, long maximum) throws Exception {
        URL url = https(raw);
        long deadline = System.nanoTime() + 180L * 1000 * 1000 * 1000;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "Modport-Android/0.1");
            connection.setRequestProperty("Accept-Encoding", "identity");
            try {
                int code = connection.getResponseCode();
                if (code >= 300 && code < 400) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("Source returned an invalid redirect.");
                    url = https(new URL(url, location).toString());
                    continue;
                }
                if (code != 200) throw new IOException("Source returned HTTP " + code + ".");
                if (connection.getContentLengthLong() > maximum)
                    throw new IOException("Download exceeds the size limit.");
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                try (InputStream in = connection.getInputStream()) {
                    byte[] buffer = new byte[32768];
                    int n; long total = 0;
                    while ((n = in.read(buffer)) != -1) {
                        if (System.nanoTime() > deadline) throw new IOException("Download timed out after three minutes.");
                        total += n;
                        if (total > maximum) throw new IOException("Download exceeds the size limit.");
                        out.write(buffer, 0, n);
                        digest.update(buffer, 0, n);
                    }
                }
                return ArchiveInspector.hex(digest.digest());
            } finally { connection.disconnect(); }
        }
        throw new IOException("Source redirected too many times.");
    }

    static List<JSONObject> load(String source) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        transfer(source, bytes, 2 * 1024 * 1024);
        JSONObject feed = new JSONObject(bytes.toString("UTF-8"));
        if (feed.optInt("formatVersion") != 1)
            throw new IOException("Expected a Modport feed with formatVersion: 1.");
        JSONArray entries = feed.getJSONArray("mods");
        if (entries.length() > 200) throw new IOException("Feeds may contain at most 200 mods.");
        ArrayList<JSONObject> result = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            String id = required(entry, "id", 100);
            if (!id.matches("[A-Za-z0-9._-]+") || !ids.add(id))
                throw new IOException("Feed contains an invalid or duplicate mod ID.");
            String sha = required(entry, "sha256", 64).toLowerCase(Locale.ROOT);
            if (!sha.matches("[a-f0-9]{64}")) throw new IOException("Every remote ZIP needs its SHA-256 checksum.");
            String target = required(entry, "gamePackage", 200);
            if (!target.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+"))
                throw new IOException("A valid Android gamePackage is required.");
            String type = entry.optString("type", "mod");
            if (!type.equals("mod") && !type.equals("theme"))
                throw new IOException("Mod type must be mod or theme.");
            JSONObject mod = new JSONObject();
            mod.put("id", "feed-" + UUID.nameUUIDFromBytes((source + "#" + id)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            mod.put("title", required(entry, "title", 120));
            mod.put("version", required(entry, "version", 80));
            mod.put("gamePackage", target);
            mod.put("description", required(entry, "description", 4000));
            mod.put("instructions", required(entry, "instructions", 6000));
            mod.put("url", https(required(entry, "downloadUrl", 2048)).toString());
            mod.put("sha256", sha).put("source", source).put("type", type);
            result.add(mod);
        }
        return result;
    }

    private static String required(JSONObject obj, String key, int max) throws Exception {
        String text = obj.getString(key).trim();
        if (text.isEmpty() || text.length() > max) throw new IOException("Invalid feed field: " + key);
        return text;
    }
}
