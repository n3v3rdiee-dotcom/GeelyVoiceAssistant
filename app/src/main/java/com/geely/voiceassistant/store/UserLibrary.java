package com.geely.voiceassistant.store;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Scripts, shortcuts, bookmarks, synonyms and saved addresses in the app's own JSON files. */
public final class UserLibrary {
    public static final class Script {
        public String id = "";
        public String phrase = "";
        public final List<String> steps = new ArrayList<String>();
    }

    public static final class Shortcut {
        public String phrase = "";
        public String packageName = "";
        public String label = "";
    }

    public static final class Bookmark {
        public String phrase = "";
        public String url = "";
    }

    public static final class Synonym {
        public String spoken = "";
        public String contact = "";
    }

    private final File dir;

    public UserLibrary(Context context) {
        dir = new File(context.getApplicationContext().getFilesDir(), "library");
        if (!dir.exists()) {
            dir.mkdirs();
        }
    }

    public List<Script> scripts() {
        List<Script> result = new ArrayList<Script>();
        JSONArray array = readArray("scripts.json");
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) {
                continue;
            }
            Script script = new Script();
            script.id = object.optString("id");
            script.phrase = object.optString("phrase");
            JSONArray steps = object.optJSONArray("steps");
            if (steps != null) {
                for (int s = 0; s < steps.length(); s++) {
                    script.steps.add(steps.optString(s));
                }
            }
            result.add(script);
        }
        return result;
    }

    public void saveScripts(List<Script> scripts) {
        JSONArray array = new JSONArray();
        try {
            for (Script script : scripts) {
                JSONObject object = new JSONObject();
                object.put("id", script.id);
                object.put("phrase", script.phrase);
                JSONArray steps = new JSONArray();
                for (String step : script.steps) {
                    steps.put(step);
                }
                object.put("steps", steps);
                array.put(object);
            }
        } catch (Exception ignored) {
        }
        write("scripts.json", array.toString());
    }

    public List<Shortcut> shortcuts() {
        List<Shortcut> result = new ArrayList<Shortcut>();
        JSONArray array = readArray("shortcuts.json");
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) {
                continue;
            }
            Shortcut shortcut = new Shortcut();
            shortcut.phrase = object.optString("phrase");
            shortcut.packageName = object.optString("package");
            shortcut.label = object.optString("label");
            result.add(shortcut);
        }
        return result;
    }

    public void saveShortcuts(List<Shortcut> shortcuts) {
        JSONArray array = new JSONArray();
        try {
            for (Shortcut shortcut : shortcuts) {
                JSONObject object = new JSONObject();
                object.put("phrase", shortcut.phrase);
                object.put("package", shortcut.packageName);
                object.put("label", shortcut.label);
                array.put(object);
            }
        } catch (Exception ignored) {
        }
        write("shortcuts.json", array.toString());
    }

    public List<Bookmark> bookmarks() {
        List<Bookmark> result = new ArrayList<Bookmark>();
        JSONArray array = readArray("bookmarks.json");
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) {
                continue;
            }
            Bookmark bookmark = new Bookmark();
            bookmark.phrase = object.optString("phrase");
            bookmark.url = object.optString("url");
            result.add(bookmark);
        }
        return result;
    }

    public void saveBookmarks(List<Bookmark> bookmarks) {
        JSONArray array = new JSONArray();
        try {
            for (Bookmark bookmark : bookmarks) {
                JSONObject object = new JSONObject();
                object.put("phrase", bookmark.phrase);
                object.put("url", bookmark.url);
                array.put(object);
            }
        } catch (Exception ignored) {
        }
        write("bookmarks.json", array.toString());
    }

    public List<Synonym> synonyms() {
        List<Synonym> result = new ArrayList<Synonym>();
        JSONArray array = readArray("synonyms.json");
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) {
                continue;
            }
            Synonym synonym = new Synonym();
            synonym.spoken = object.optString("spoken");
            synonym.contact = object.optString("contact");
            result.add(synonym);
        }
        return result;
    }

    public void saveSynonyms(List<Synonym> synonyms) {
        JSONArray array = new JSONArray();
        try {
            for (Synonym synonym : synonyms) {
                JSONObject object = new JSONObject();
                object.put("spoken", synonym.spoken);
                object.put("contact", synonym.contact);
                array.put(object);
            }
        } catch (Exception ignored) {
        }
        write("synonyms.json", array.toString());
    }

    public String homeAddress() {
        return readObject("addresses.json").optString("home");
    }

    public String workAddress() {
        return readObject("addresses.json").optString("work");
    }

    public void saveAddress(boolean home, String value) {
        JSONObject object = readObject("addresses.json");
        try {
            object.put(home ? "home" : "work", value == null ? "" : value);
        } catch (Exception ignored) {
        }
        write("addresses.json", object.toString());
    }

    public JSONObject exportAll(SettingsStore settings) {
        JSONObject root = new JSONObject();
        try {
            root.put("format", "geely-voice-assistant-backup");
            root.put("version", 1);
            JSONObject prefs = new JSONObject();
            for (java.util.Map.Entry<String, ?> entry : settings.raw().getAll().entrySet()) {
                Object value = entry.getValue();
                if (value instanceof java.util.Set) {
                    JSONArray array = new JSONArray();
                    for (Object item : (java.util.Set<?>) value) {
                        array.put(String.valueOf(item));
                    }
                    prefs.put(entry.getKey(), array);
                } else {
                    prefs.put(entry.getKey(), value);
                }
            }
            root.put("settings", prefs);
            root.put("scripts", readArray("scripts.json"));
            root.put("shortcuts", readArray("shortcuts.json"));
            root.put("bookmarks", readArray("bookmarks.json"));
            root.put("synonyms", readArray("synonyms.json"));
            root.put("addresses", readObject("addresses.json"));
        } catch (Exception ignored) {
        }
        return root;
    }

    public boolean importAll(SettingsStore settings, JSONObject root) {
        if (root == null || !"geely-voice-assistant-backup".equals(root.optString("format"))) {
            return false;
        }
        JSONObject prefs = root.optJSONObject("settings");
        if (prefs != null) {
            android.content.SharedPreferences.Editor editor = settings.raw().edit().clear();
            java.util.Iterator<String> keys = prefs.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = prefs.opt(key);
                if (value instanceof Boolean) {
                    editor.putBoolean(key, (Boolean) value);
                } else if (value instanceof Integer) {
                    editor.putInt(key, (Integer) value);
                } else if (value instanceof Long) {
                    editor.putLong(key, (Long) value);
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
            editor.commit();
        }
        writeArray("scripts.json", root.optJSONArray("scripts"));
        writeArray("shortcuts.json", root.optJSONArray("shortcuts"));
        writeArray("bookmarks.json", root.optJSONArray("bookmarks"));
        writeArray("synonyms.json", root.optJSONArray("synonyms"));
        JSONObject addresses = root.optJSONObject("addresses");
        if (addresses != null) {
            write("addresses.json", addresses.toString());
        }
        return true;
    }

    private void writeArray(String name, JSONArray array) {
        write(name, array == null ? "[]" : array.toString());
    }

    private JSONArray readArray(String name) {
        try {
            return new JSONArray(read(name, "[]"));
        } catch (Exception error) {
            return new JSONArray();
        }
    }

    private JSONObject readObject(String name) {
        try {
            return new JSONObject(read(name, "{}"));
        } catch (Exception error) {
            return new JSONObject();
        }
    }

    private String read(String name, String fallback) {
        File file = new File(dir, name);
        if (!file.isFile()) {
            return fallback;
        }
        try (FileInputStream input = new FileInputStream(file)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        } catch (Exception error) {
            return fallback;
        }
    }

    private void write(String name, String text) {
        File file = new File(dir, name);
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }
}
