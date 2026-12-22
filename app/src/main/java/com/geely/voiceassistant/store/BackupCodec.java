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
            "sound_profile", "custom_gain", "night_enabled", "night_gain", "night_start", "night_end",
            "color_results", "response_seconds", "cloud_level", "command_aliases",
            "assistant_enabled",
            "wake_enabled",
            "wake_phrase",
            "passenger_pause",
            "listen_timeout_ms",
            "result_delay_ms",
            "command_gap_ms",
            "noise_suppress", "noise_suppress_mode", "echo_cancel_mode",
            "echo_cancel",
            "tts_enabled",
            "short_replies",
            "audio_channel",
            "island_scale_percent",
            "other_audio_mode",
            "success_enabled", "success_tone", "success_volume",
            "failure_enabled", "failure_tone", "failure_volume",
            "earcons_enabled", "cue_volume", "cue_tone", "speech_volume", "reply_mode",
            "autostart",
            "cloud_position", "cloud_color", "cloud_opacity", "cloud_square", "cloud_animate",
            "favorite_phrases",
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
        if (!Integer.valueOf(VERSION).equals(root.opt("version"))) {
            return false;
        }
        if (root.has("settings") && !validSettings(root.optJSONObject("settings"))) {
            return false;
        }
        for (String group : GROUPS) {
            if (root.has(group) && !validGroup(group, root.optJSONObject(group))) return false;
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

    static final String[] GROUPS = {"screen_appearance", "gva_widget", "updates"};

    private static boolean range(Object value, int min, int max) {
        return value instanceof Integer n && n >= min && n <= max;
    }

    private static boolean validGroup(String group, JSONObject data) {
        if (data == null) return false;
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = data.opt(key);
            boolean valid = switch (group + "." + key) {
                case "screen_appearance.accent" -> range(value, 0, 2);
                case "screen_appearance.large", "gva_widget.compact", "updates.previews" -> value instanceof Boolean;
                case "gva_widget.title" -> value instanceof String text && text.length() <= 64;
                case "gva_widget.title_sp" -> range(value, 16, 36);
                case "gva_widget.font_sp" -> range(value, 16, 28);
                case "gva_widget.theme", "gva_widget.shortcut" -> range(value, 0, 3);
                case "gva_widget.opacity" -> range(value, -1, 100);
                case "gva_widget.radius" -> range(value, -1, 40);
                default -> false;
            };
            if (!valid) return false;
        }
        return true;
    }

    private static boolean validFavorites(Object value) {
        if (!(value instanceof String text) || text.length() > 160000) return false;
        try {
            JSONArray list = new JSONArray(text);
            if (list.length() > 50) return false;
            for (int i = 0; i < list.length(); i++) {
                if (!(list.opt(i) instanceof String phrase) || phrase.trim().isEmpty() || phrase.length() > 512)
                    return false;
            }
            return true;
        } catch (org.json.JSONException invalid) {
            return false;
        }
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
            if (key.equals("noise_suppress_mode") || key.equals("echo_cancel_mode")) {
                if (!(value instanceof Integer mode) || mode < 0 || mode > 2) return false;
            } else if (key.equals("command_aliases")) {
                if (!(value instanceof String json) || !com.geely.voiceassistant.command.CommandAliases.valid(json)) return false;
            } else if (key.equals("response_seconds")) {
                if (!range(value, 0, 8)) return false;
            } else if (key.equals("night_start") || key.equals("night_end")) {
                if (!range(value, 0, 23)) return false;
            } else if (key.equals("custom_gain") || key.equals("night_gain")) {
                if (!range(value, 1, 100)) return false;
            } else if (key.equals("sound_profile")) {
                if (!range(value, 0, 3)) return false;
            } else if (key.equals("cue_tone") || key.equals("success_tone") || key.equals("failure_tone")) {
                if (!range(value, 0, SettingsStore.CUE_COUNT - 1)) return false;
            } else if (key.equals("reply_mode")) {
                if (!range(value, 0, 3)) return false;
            } else if (key.equals("cue_volume") || key.equals("speech_volume")
                    || key.equals("success_volume") || key.equals("failure_volume")) {
                if (!range(value, 1, 100)) return false;
            } else if (key.equals("favorite_phrases")) {
                if (!validFavorites(value)) return false;
            } else if (key.equals("cloud_color") || key.equals("cloud_position")) {
                if (!range(value, 0, 2)) return false;
            } else if (key.equals("cloud_opacity")) {
                if (!range(value, 0, 100)) return false;
            } else if (key.equals("disabled_functions")) {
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
                    || key.equals("car_model")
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
