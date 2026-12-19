package com.geely.voiceassistant.store;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Validates a GeelyVoiceAssistant backup and keeps only known setting keys. */
public final class BackupCodec {
    public static final String FORMAT = "geely-voice-assistant-backup";
    public static final int VERSION = 1;

    private static final Set<String> KEYS = new HashSet<String>(Arrays.asList(
            "assistant_enabled",
            "wake_enabled",
            "wake_phrase",
            "passenger_pause",
            "listen_timeout_ms",
            "result_delay_ms",
            "command_gap_ms",
            "noise_suppress",
            "echo_cancel",
            "tts_enabled",
            "short_replies",
            "audio_channel",
            "island_scale_percent",
            "other_audio_mode",
            "earcons_enabled",
            "autostart",
            "last_result",
            "car_model",
            "module_order",
            "disabled_functions",
            "phonebook_profile"));

    private BackupCodec() {
    }

    public static boolean valid(JSONObject root) {
        if (root == null || !FORMAT.equals(root.optString("format"))) {
            return false;
        }
        if (root.optInt("version", -1) != VERSION) {
            return false;
        }
        if (root.has("settings") && !validSettings(root.optJSONObject("settings"))) {
            return false;
        }
        if (!arrayOrAbsent(root, "scripts")
                || !arrayOrAbsent(root, "shortcuts")
                || !arrayOrAbsent(root, "bookmarks")
                || !arrayOrAbsent(root, "synonyms")) {
            return false;
        }
        if (root.has("addresses") && root.optJSONObject("addresses") == null) {
            return false;
        }
        return objectsIn(root.optJSONArray("scripts"))
                && objectsIn(root.optJSONArray("shortcuts"))
                && objectsIn(root.optJSONArray("bookmarks"))
                && objectsIn(root.optJSONArray("synonyms"));
    }

    private static boolean validSettings(JSONObject settings) {
        if (settings == null) {
            return false;
        }
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!allowedKey(key)) {
                continue;
            }
            Object value = settings.opt(key);
            if (key.equals("disabled_functions")) {
                if (!(value instanceof JSONArray)) {
                    return false;
                }
                JSONArray items = (JSONArray) value;
                for (int i = 0; i < items.length(); i++) {
                    if (!(items.opt(i) instanceof String)) {
                        return false;
                    }
                }
            } else if (key.equals("listen_timeout_ms") || key.equals("result_delay_ms")
                    || key.equals("command_gap_ms")
                    || key.equals("phonebook_profile")
                    || key.equals("audio_channel")
                    || key.equals("island_scale_percent")) {
                if (!(value instanceof Integer)) {
                    return false;
                }
            } else if (key.equals("wake_phrase") || key.equals("other_audio_mode")
                    || key.equals("last_result") || key.equals("car_model")
                    || key.equals("module_order") || key.startsWith("default_app_")) {
                if (!(value instanceof String)) {
                    return false;
                }
            } else if (!(value instanceof Boolean)) {
                return false;
            }
        }
        return true;
    }

    public static boolean allowedKey(String key) {
        if (key == null || key.isEmpty()) {
            return false;
        }
        if (KEYS.contains(key)) {
            return true;
        }
        if (key.startsWith("module_")) {
            String id = key.substring("module_".length());
            for (String module : SettingsStore.MODULE_IDS) {
                if (module.equals(id)) {
                    return true;
                }
            }
            return false;
        }
        return key.startsWith("default_app_") && key.length() > "default_app_".length();
    }

    public static JSONObject allowedSettings(JSONObject prefs) {
        JSONObject kept = new JSONObject();
        if (prefs == null) {
            return kept;
        }
        Iterator<String> keys = prefs.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!allowedKey(key)) {
                continue;
            }
            try {
                kept.put(key, prefs.opt(key));
            } catch (Exception ignored) {
            }
        }
        return kept;
    }

    private static boolean arrayOrAbsent(JSONObject root, String name) {
        return !root.has(name) || root.optJSONArray(name) != null;
    }

    private static boolean objectsIn(JSONArray array) {
        if (array == null) {
            return true;
        }
        for (int i = 0; i < array.length(); i++) {
            if (array.optJSONObject(i) == null) {
                return false;
            }
        }
        return true;
    }
}
