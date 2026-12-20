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
        return apply(dir, preferences, root, java.util.Collections.emptyMap());
    }

    private static volatile boolean applying;

    public static boolean applying() { return applying; }

    static synchronized boolean apply(File dir, Preferences preferences, JSONObject root,
                                      Map<String, Preferences> groups) {
        applying = true;
        try {
            return applyLocked(dir, preferences, root, groups);
        } finally {
            applying = false;
        }
    }

    private static boolean applyLocked(File dir, Preferences preferences, JSONObject root,
                                      Map<String, Preferences> groups) {
        if (!BackupCodec.valid(root)) {
            return false;
        }
        ImportJournal journal = new ImportJournal(dir);
        journal.recover(preferences, groups);
        Map<String, String> previousFiles = snapshotFiles(dir);
        Map<String, ?> previousPrefs = preferences.snapshot();
        Map<String, String> touched = new LinkedHashMap<>();
        boolean settingsTouched = false;
        Map<String, Map<String, ?>> previousGroups = new LinkedHashMap<>();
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
            for (String key : BackupCodec.GROUPS) {
                if (!root.has(key)) continue;
                Preferences group = groups.get(key);
                if (group == null) throw new IllegalStateException("Missing preferences " + key);
                previousGroups.put(key, group.snapshot());
            }
            journal.prepare(root, previousFiles, previousPrefs, previousGroups);
            settingsTouched = root.has("settings");
            if (settingsTouched && !preferences.replace(BackupCodec.allowedSettings(root.optJSONObject("settings")))) {
                throw new IllegalStateException("Settings write failed");
            }
            for (String key : BackupCodec.GROUPS) {
                if (!root.has(key)) continue;
                if (!groups.get(key).replace(root.optJSONObject(key))) throw new IllegalStateException("Cannot write " + key);
            }
            for (String key : FILES) {
                if (!root.has(key)) {
                    continue;
                }
                File staged = new File(staging, key + ".json");
                String text = new String(Files.readAllBytes(staged.toPath()), StandardCharsets.UTF_8);
                touched.put(key, previousFiles.get(key));
                if (!writer.write(new File(dir, key + ".json"), text)) {
                    throw new IllegalStateException("Backup write failed for " + key);
                }
            }
            deleteTree(staging);
            journal.finish();
            return true;
        } catch (Exception error) {
            IllegalStateException rollback = new IllegalStateException("Backup rollback failed", error);
            try {
                restoreFiles(dir, touched, rollback);
                for (String key : previousGroups.keySet()) {
                    try {
                        if (!groups.get(key).restore(previousGroups.get(key))) {
                            rollback.addSuppressed(new IllegalStateException("Cannot restore " + key));
                        }
                    } catch (RuntimeException failure) {
                        rollback.addSuppressed(failure);
                    }
                }
                try {
                    if (settingsTouched && !preferences.restore(previousPrefs)) {
                        rollback.addSuppressed(new IllegalStateException("Settings rollback failed"));
                    }
                } catch (RuntimeException failure) {
                    rollback.addSuppressed(failure);
                }
            } finally {
                deleteTree(staging);
            }
            if (rollback.getSuppressed().length > 0) throw rollback;
            journal.finish();
            if (error instanceof RuntimeException) {
                throw (RuntimeException) error;
            }
            throw new IllegalStateException("Backup import failed", error);
        }
    }

    public static synchronized void recover(android.content.Context app) {
        File dir = new File(app.getFilesDir(), "library");
        ImportJournal journal = new ImportJournal(dir);
        if (!journal.pending()) return;
        Map<String, Preferences> groups = new LinkedHashMap<>();
        for (String key : BackupCodec.GROUPS) groups.put(key, sharedPreferences(app.getSharedPreferences(key, 0)));
        journal.recover(sharedPreferences(new SettingsStore(app).raw()), groups);
        deleteTree(new File(dir, "import-staging"));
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

    private static void restoreFiles(File dir, Map<String, String> snapshot, Exception rollback) {
        for (Map.Entry<String, String> entry : snapshot.entrySet()) {
            File file = new File(dir, entry.getKey() + ".json");
            String previous = entry.getValue();
            try {
                boolean restored = previous == null ? !file.exists() || file.delete()
                        : AtomicFiles.write(file, previous);
                if (!restored) {
                    rollback.addSuppressed(new IllegalStateException("Failed to restore " + entry.getKey()));
                }
            } catch (RuntimeException failure) {
                rollback.addSuppressed(failure);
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
