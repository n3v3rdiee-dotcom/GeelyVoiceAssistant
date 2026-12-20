package com.geely.voiceassistant.command;

import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.PhraseSplit;
import com.geely.voiceassistant.voice.StopListen;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONObject;
import org.json.JSONException;

/** Single commands only. Aliases are separate from contact names and cannot invoke each other. */
public final class CommandAliases {
    static final String KEY = "command_aliases";
    private CommandAliases() {}

    static boolean single(String text) {
        return !text.isEmpty() && text.length() <= 100 && text.equals(PhraseSplit.normalize(text))
                && !StopListen.matches(text) && !text.matches("(?:.* )?(?:не|нет|отмена|и|потом|затем|после этого)(?: .*)?");
    }

    static boolean allowedTarget(String id) {
        return "car".equals(id) || "screen".equals(id) || "player".equals(id)
                || "navigation".equals(id) || "yandex".equals(id) || "browser".equals(id);
    }

    private static Map<String, String> decode(String json) throws JSONException {
        if (json.length() > 30000) throw new JSONException("size");
        JSONObject obj = new JSONObject(json);
        if (obj.length() > 50) throw new JSONException("count");
        Map<String, String> pairs = new LinkedHashMap<>();
        var keys = obj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!(obj.opt(key) instanceof String value) || !single(key) || !single(value)
                    || key.equals(value) || obj.has(value)) throw new JSONException("alias");
            pairs.put(key, value);
        }
        return pairs;
    }

    public static boolean valid(String json) {
        try { decode(json); return true; }
        catch (JSONException invalid) { return false; }
    }

    public static Map<String, String> read(SettingsStore settings) {
        try { return decode(settings.raw().getString(KEY, "{}")); }
        catch (JSONException invalid) { return new LinkedHashMap<>(); }
    }

    public static void save(SettingsStore settings, Map<String, String> pairs) {
        if (pairs.isEmpty()) settings.raw().edit().remove(KEY).apply();
        else settings.raw().edit().putString(KEY, new JSONObject(pairs).toString()).apply();
    }
}
