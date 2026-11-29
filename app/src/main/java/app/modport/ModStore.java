package app.modport;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;

/** App-private, crash-safe state. Never stores user folder content in the catalog. */
final class ModStore {
    private final AtomicFile stateFile;
    final File packages;
    JSONObject state;

    ModStore(Context context) throws Exception {
        stateFile = new AtomicFile(new File(context.getFilesDir(), "modport.json"));
        packages = new File(context.getFilesDir(), "packages");
        if (!packages.isDirectory() && !packages.mkdirs())
            throw new IOException("Cannot create private mod storage.");
        if (stateFile.getBaseFile().exists()) {
            try (InputStream in = stateFile.openRead()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) bytes.write(buffer, 0, n);
                state = new JSONObject(bytes.toString("UTF-8"));
            }
        } else {
            state = new JSONObject();
            state.put("mods", new JSONArray()).put("installs", new JSONArray()).put("sources", new JSONArray());
        }
        // Add new feature state without resetting an existing user's packages or receipts.
        if (!state.has("romRoots")) state.put("romRoots", new JSONArray());
        if (!state.has("dashboard")) state.put("dashboard", new JSONObject());
        if (!state.has("recomps")) state.put("recomps", new JSONArray());
        if (!state.has("recompDownloads")) state.put("recompDownloads", new JSONArray());
        if (!state.has("emulators")) state.put("emulators", new JSONArray());
        if (!state.has("appearance")) state.put("appearance", "dark");
        for(String key:new String[]{"recomps","recompDownloads"}){
            JSONArray records=state.optJSONArray(key);
            if(records!=null)for(int i=0;i<records.length();i++){
                JSONObject entry=records.optJSONObject(i);if(entry!=null)RecompCatalog.useEnglish(entry);
            }
        }
        android.content.SharedPreferences browse=context.getSharedPreferences("recomp_browser",0);
        String platform=browse.getString("platform","All platforms");
        String english=RecompCatalog.englishPlatform(platform);
        if(!english.equals(platform))browse.edit().putString("platform",english).apply();
        save();
    }

    synchronized void save() throws Exception {
        FileOutputStream out = null;
        try {
            out = stateFile.startWrite();
            out.write(state.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            stateFile.finishWrite(out);
        } catch (Exception e) {
            if (out != null) stateFile.failWrite(out);
            throw e;
        }
    }

    JSONArray mods() { return state.optJSONArray("mods"); }
    JSONArray installs() { return state.optJSONArray("installs"); }
    JSONArray sources() { return state.optJSONArray("sources"); }
    JSONArray romRoots() { return state.optJSONArray("romRoots"); }
    JSONObject dashboard() { return state.optJSONObject("dashboard"); }
    JSONArray recomps() { return state.optJSONArray("recomps"); }
    JSONArray recompDownloads() { return state.optJSONArray("recompDownloads"); }
    JSONArray emulators() { return state.optJSONArray("emulators"); }
    boolean featureVisible(String key) { return dashboard().optBoolean(key, true); }
    boolean showUnavailableArtwork(){return state.optBoolean("showUnavailableArtwork",false);}

    void putRomRoot(JSONObject root) throws Exception {
        for (int i = 0; i < romRoots().length(); i++) {
            if (romRoots().getJSONObject(i).getString("uri").equals(root.getString("uri"))) {
                romRoots().put(i, root); save(); return;
            }
        }
        romRoots().put(root); save();
    }

    JSONObject mod(String id) {
        for (int i = 0; i < mods().length(); i++)
            if (mods().optJSONObject(i).optString("id").equals(id)) return mods().optJSONObject(i);
        return null;
    }

    JSONObject install(String modId) {
        for (int i = 0; i < installs().length(); i++)
            if (installs().optJSONObject(i).optString("modId").equals(modId))
                return installs().optJSONObject(i);
        return null;
    }

    File archive(JSONObject mod) throws IOException {
        String name = mod.optString("archive");
        if (!name.matches("[a-f0-9-]+\\.zip")) throw new IOException("No downloaded package.");
        return new File(packages, name);
    }

    void putMod(JSONObject mod) throws Exception {
        for (int i = 0; i < mods().length(); i++) {
            if (mods().optJSONObject(i).optString("id").equals(mod.optString("id"))) {
                mods().put(i, mod); save(); return;
            }
        }
        mods().put(mod); save();
    }

    void removeInstall(JSONObject install) throws Exception {
        for (int i = installs().length() - 1; i >= 0; i--)
            if (installs().optJSONObject(i).optString("modId").equals(install.optString("modId")))
                installs().remove(i);
        save();
    }
}
