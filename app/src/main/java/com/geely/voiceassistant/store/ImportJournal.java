package com.geely.voiceassistant.store;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Private undo record. Its presence means the import has not committed. */
final class ImportJournal {
    private final File file;

    ImportJournal(File dir) { file = new File(dir, "import-undo.json"); }
    boolean pending() { return file.exists(); }

    void prepare(JSONObject incoming, Map<String, String> files, Map<String, ?> prefs,
                 Map<String, Map<String, ?>> groups) throws JSONException {
        JSONObject record = new JSONObject();
        JSONObject originals = new JSONObject();
        for (String key : BackupImport.FILES) {
            if (!incoming.has(key)) continue;
            String old = files.get(key);
            originals.put(key, old == null ? JSONObject.NULL : old);
        }
        record.put("files", originals);
        if (incoming.has("settings")) record.put("settings", encode(prefs));
        for (var group : groups.entrySet()) record.put(group.getKey(), encode(group.getValue()));
        if (!AtomicFiles.write(file, record.toString())) throw new IllegalStateException("Cannot journal import");
    }

    private static JSONObject encode(Map<String, ?> prefs) throws JSONException {
        JSONObject data = new JSONObject();
        for (var entry : prefs.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Set<?> set) value = new JSONArray(set);
            else if (value instanceof Long) value = new JSONObject().put("long", value.toString());
            else if (value instanceof Float) value = new JSONObject().put("float", value.toString());
            data.put(entry.getKey(), value);
        }
        return data;
    }

    private static Map<String, Object> decode(JSONObject data) throws JSONException {
        Map<String, Object> prefs = new LinkedHashMap<>();
        var keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = data.get(key);
            if (value instanceof JSONArray array) {
                Set<String> set = new LinkedHashSet<>();
                for (int i = 0; i < array.length(); i++) set.add(array.getString(i));
                value = set;
            } else if (value instanceof JSONObject number) {
                if (number.has("long")) value = Long.valueOf(number.getString("long"));
                else value = Float.valueOf(number.getString("float"));
            }
            prefs.put(key, value);
        }
        return prefs;
    }

    void recover(BackupImport.Preferences prefs, Map<String, BackupImport.Preferences> groups) {
        if (!pending()) return;
        try {
            JSONObject record = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            JSONObject files = record.getJSONObject("files");
            for (String key : BackupImport.FILES) {
                if (!files.has(key)) continue;
                File target = new File(file.getParentFile(), key + ".json");
                boolean ok = files.isNull(key) ? !target.exists() || target.delete()
                        : AtomicFiles.write(target, files.getString(key));
                if (!ok) throw new IllegalStateException("Cannot recover " + key);
            }
            for (String key : BackupCodec.GROUPS) {
                if (record.has(key) && !groups.get(key).restore(decode(record.getJSONObject(key))))
                    throw new IllegalStateException("Cannot recover " + key);
            }
            if (record.has("settings") && !prefs.restore(decode(record.getJSONObject("settings"))))
                throw new IllegalStateException("Cannot recover settings");
            finish();
        } catch (Exception failure) {
            throw new IllegalStateException("Unfinished import", failure);
        }
    }

    void finish() {
        if (pending() && !file.delete()) throw new IllegalStateException("Cannot retire import journal");
    }
}
