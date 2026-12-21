package com.geely.voiceassistant;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Local data only. Aggregate counters never include the command or its reply. */
final class UsageData {
    static final int LIMIT = 50;
    enum Result {
        OK("Выполнено"), FAILED("Ошибка"), UNKNOWN("Не распознано"), TIMEOUT("Нет речи");
        final String label;
        Result(String label) { this.label = label; }
    }

    static JSONArray list(String json) {
        try { return new JSONArray(json); }
        catch (JSONException invalid) { return new JSONArray(); }
    }

    static JSONArray prepend(JSONArray previous, Object item) {
        return prepend(previous, item, LIMIT);
    }

    static JSONArray prepend(JSONArray previous, Object item, int limit) {
        JSONArray next = new JSONArray().put(item);
        for (int i = 0; i < previous.length() && next.length() < limit; i++) next.put(previous.opt(i));
        return next;
    }

    static String clip(String text) {
        if (text == null) return "";
        String value = text.trim();
        if (value.length() <= 512) return value;
        return value.substring(0, Character.isHighSurrogate(value.charAt(511)) ? 511 : 512);
    }

    static JSONArray toggle(JSONArray saved, String phrase) {
        String value = clip(phrase);
        if (value.isEmpty()) return saved;
        for (int i = 0; i < saved.length(); i++) {
            if (value.equalsIgnoreCase(saved.optString(i))) {
                saved.remove(i);
                return saved;
            }
        }
        return saved.length() >= LIMIT ? saved : prepend(saved, value);
    }

    static JSONObject entry(long time, String text, String reply, Result result, long listen, long route)
            throws JSONException {
        return new JSONObject().put("time", time).put("text", clip(text)).put("reply", clip(reply))
                .put("result", result.label).put("listen", listen).put("route", route);
    }

    static JSONObject stats(String json) {
        try { return new JSONObject(json); }
        catch (JSONException invalid) { return new JSONObject(); }
    }

    static boolean logUnknown(boolean consent, Result result, String text) {
        return consent && result == Result.UNKNOWN && !clip(text).isEmpty();
    }

    static void recovery(JSONObject stats, boolean returned, long time) throws JSONException {
        String key = returned ? "returns" : "reopens";
        stats.put(key, stats.optLong(key) + 1);
        if (returned) stats.put("lastReturn", time);
    }

    static void add(JSONObject stats, Result result, long listen, long route) throws JSONException {
        String key = result.name();
        stats.put(key, stats.optLong(key) + 1);
        if (result != Result.TIMEOUT) {
            stats.put("listen", stats.optLong("listen") + listen);
            stats.put("route", stats.optLong("route") + route);
            stats.put("lastListen", listen).put("lastRoute", route);
        }
    }

    static void activation(JSONObject stats, long ms) throws JSONException {
        stats.put("wake", stats.optLong("wake") + 1);
        stats.put("wakeMeasured", stats.optLong("wakeMeasured") + 1);
        stats.put("wakeTotalMs", stats.optLong("wakeTotalMs") + ms);
        stats.put("wakeLastMs", ms);
    }

    static String summary(JSONObject s) {
        long start = s.optLong("starts");
        long count = s.optLong("OK") + s.optLong("FAILED") + s.optLong("UNKNOWN");
        String last = s.optLong("lastReturn") > 0
                ? java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(s.optLong("lastReturn"))) : "—";
        String text = "Перезапуски микрофона — " + s.optLong("reopens") + " · сигнал вернулся — "
                + s.optLong("returns") + "\nПоследнее восстановление — " + last + "\nСеансов — " + start + "  ·  голосом — " + s.optLong("wake")
                + "\nВыполнено — " + s.optLong("OK") + "  ·  ошибок — " + s.optLong("FAILED")
                + "\nНе распознано — " + s.optLong("UNKNOWN") + "  ·  без речи — " + s.optLong("TIMEOUT");
        long measured = s.optLong("wakeMeasured");
        if (measured > 0) text += "\nГолосовая активация — последняя " + s.optLong("wakeLastMs")
                + " мс · средняя " + s.optLong("wakeTotalMs") / measured + " мс";
        if (start > 0) text += "\nПодготовка сеанса в среднем — " + s.optLong("startMs") / start + " мс";
        if (s.has("lastTotalMs")) text += "\nОт начала сеанса до выполнения последней команды — "
                + s.optLong("lastTotalMs") + " мс";
        if (count > 0) text += "\nДо получения текста — " + s.optLong("listen") / count
                + " мс  ·  последняя — " + s.optLong("lastListen") + " мс"
                + "\nВыполнение — " + s.optLong("route") / count
                + " мс  ·  последняя — " + s.optLong("lastRoute") + " мс";
        return text;
    }
}
