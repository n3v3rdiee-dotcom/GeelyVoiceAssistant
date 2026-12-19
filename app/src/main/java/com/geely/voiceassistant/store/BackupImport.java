package com.geely.voiceassistant.store;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Replaces backup files and settings together. A failed write restores the previous data. */
public final class BackupImport {
    static final String[] FILES = {"scripts", "shortcuts", "bookmarks", "synonyms", "addresses"};

    public interface Preferences {
        Map<String, ?> snapshot();

        boolean replace(JSONObject settings);

        boolean restore(Map<String, ?> snapshot);
    }

    interface FileWriter {
        boolean write(File file, String text);
    }

    static FileWriter writer = AtomicFiles::write;

    private BackupImport() {
    }

    public static boolean apply(File dir, Preferences preferences, JSONObject root) {
        if (!BackupCodec.valid(root)) {
            return false;
        }
        Map<String, String> previousFiles = snapshotFiles(dir);
        Map<String, ?> previousPrefs = preferences.snapshot();
        File staging = new File(dir, "import-staging");
        try {
            deleteTree(staging);
            if (!staging.mkdirs() && !staging.isDirectory()) {
                throw new IllegalStateException("Backup staging failed");
            }
            for (String key : FILES) {
                if (root.has(key) && !AtomicFiles.write(new File(staging, key + ".json"), root.opt(key).toString())) {
                    throw new IllegalStateException("Backup write failed for " + key);
                }
            }
            if (root.has("settings") && !preferences.replace(BackupCodec.allowedSettings(root.optJSONObject("settings")))) {
                throw new IllegalStateException("Settings write failed");
            }
            for (String key : FILES) {
                if (!root.has(key)) {
                    continue;
                }
                File staged = new File(staging, key + ".json");
                String text = new String(Files.readAllBytes(staged.toPath()), StandardCharsets.UTF_8);
                if (!writer.write(new File(dir, key + ".json"), text)) {
                    throw new IllegalStateException("Backup write failed for " + key);
                }
            }
            deleteTree(staging);
            return true;
        } catch (Exception error) {
            restoreFiles(dir, previousFiles);
            if (!preferences.restore(previousPrefs)) {
                throw new IllegalStateException("Backup rollback failed", error);
            }
            deleteTree(staging);
            if (error instanceof RuntimeException) {
                throw (RuntimeException) error;
            }
            throw new IllegalStateException("Backup import failed", error);
        }
    }

    public static Preferences sharedPreferences(android.content.SharedPreferences prefs) {
        return new Preferences() {
            @Override
            public Map<String, ?> snapshot() {
                return new LinkedHashMap<String, Object>(prefs.getAll());
            }

            @Override
            public boolean replace(JSONObject settings) {
                android.content.SharedPreferences.Editor editor = prefs.edit().clear();
                writeSettings(editor, settings);
                return editor.commit();
            }

            @Override
            public boolean restore(Map<String, ?> snapshot) {
                android.content.SharedPreferences.Editor editor = prefs.edit().clear();
                if (snapshot != null) {
                    for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
                        Object value = entry.getValue();
                        if (value instanceof Boolean) {
                            editor.putBoolean(entry.getKey(), (Boolean) value);
                        } else if (value instanceof Integer) {
                            editor.putInt(entry.getKey(), (Integer) value);
                        } else if (value instanceof Long) {
                            editor.putLong(entry.getKey(), (Long) value);
                        } else if (value instanceof Float) {
                            editor.putFloat(entry.getKey(), (Float) value);
                        } else if (value instanceof java.util.Set) {
                            java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<String>();
                            for (Object item : (java.util.Set<?>) value) {
                                set.add(String.valueOf(item));
                            }
                            editor.putStringSet(entry.getKey(), set);
                        } else if (value != null) {
                            editor.putString(entry.getKey(), String.valueOf(value));
                        }
                    }
                }
                return editor.commit();
            }
        };
    }

    static void writeSettings(android.content.SharedPreferences.Editor editor, JSONObject prefs) {
        if (prefs == null) {
            return;
        }
        java.util.Iterator<String> keys = prefs.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = prefs.opt(key);
            if (value instanceof Boolean) {
                editor.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                editor.putInt(key, (Integer) value);
            } else if (value instanceof JSONArray) {
                java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<String>();
                JSONArray array = (JSONArray) value;
                for (int i = 0; i < array.length(); i++) {
                    set.add(array.optString(i));
                }
                editor.putStringSet(key, set);
            } else if (value != null) {
                editor.putString(key, String.valueOf(value));
            }
        }
    }

    private static Map<String, String> snapshotFiles(File dir) {
        Map<String, String> snapshot = new LinkedHashMap<String, String>();
        for (String key : FILES) {
            File file = new File(dir, key + ".json");
            if (!file.isFile()) {
                snapshot.put(key, null);
                continue;
            }
            try {
                snapshot.put(key, new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            } catch (Exception error) {
                throw new IllegalStateException("Backup snapshot failed for " + key, error);
            }
        }
        return snapshot;
    }

    private static void restoreFiles(File dir, Map<String, String> snapshot) {
        for (String key : FILES) {
            File file = new File(dir, key + ".json");
            String previous = snapshot.get(key);
            if (previous == null) {
                if (file.exists() && !file.delete()) {
                    throw new IllegalStateException("Backup rollback failed for " + key);
                }
                continue;
            }
            if (!AtomicFiles.write(file, previous)) {
                throw new IllegalStateException("Backup rollback failed for " + key);
            }
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        }
        file.delete();
    }
}
