package com.geely.voiceassistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Session observer. Formatting and writes run off the audio thread. */
final class Usage {
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context app;
    private long start, ready;
    private int generation;
    private static volatile int revision;
    // Only accessed by the main-thread queue, in the same order as the session events.
    private String pendingReply;
    private int replyRevision;

    Usage(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("private_usage", Context.MODE_PRIVATE);
    }

    boolean enabled(String key) { return prefs.getBoolean(key, false); }
    void enable(String key, boolean enabled) {
        revision++;
        prefs.edit().putBoolean(key, enabled).apply();
    }
    void clear(String key) {
        revision++;
        prefs.edit().remove(key).apply();
    }
    JSONArray unknown() { return UsageData.list(prefs.getString("unknown", "[]")); }

    void recovery(boolean returned) {
        int token = revision;
        long time = System.currentTimeMillis();
        main.post(() -> {
            if (token != revision || !enabled("measure")) return;
            try {
                JSONObject stats = counters();
                UsageData.recovery(stats, returned, time);
                prefs.edit().putString("stats", stats.toString()).apply();
            } catch (JSONException ignored) { }
        });
    }

    JSONArray history() { return UsageData.list(prefs.getString("history", "[]")); }
    private JSONObject counters() { return UsageData.stats(prefs.getString("stats", "{}")); }
    String summary() { return UsageData.summary(counters()); }

    void begin() {
        generation = revision;
        start = SystemClock.elapsedRealtime();
    }

    void ready(boolean wake, boolean preview) {
        ready = SystemClock.elapsedRealtime();
        if (!preview) confirmed(wake);
    }

    void confirmed(boolean wake) {
        long elapsed = ready - start;
        int token = generation;
        main.post(() -> {
            if (token != revision || !enabled("measure")) return;
            try {
                JSONObject stats = counters();
                stats.put("starts", stats.optLong("starts") + 1);
                stats.put("startMs", stats.optLong("startMs") + elapsed);
                if (wake) stats.put("wake", stats.optLong("wake") + 1);
                prefs.edit().putString("stats", stats.toString()).apply();
            } catch (JSONException ignored) { }
        });
    }

    void nextTurn() { ready = SystemClock.elapsedRealtime(); }

    void finish(String text, String reply, UsageData.Result result, long received, long route) {
        long listen = Math.max(0, received - ready);
        long time = System.currentTimeMillis();
        int token = generation;
        main.post(() -> {
            if (token != revision) return;
            try {
                if (enabled("measure")) {
                    JSONObject stats = counters();
                    UsageData.add(stats, result, listen, route);
                    prefs.edit().putString("stats", stats.toString()).apply();
                }
                if (UsageData.logUnknown(enabled("rememberUnknown"), result, text)) {
                    JSONObject item = UsageData.entry(time, text, reply, result, listen, route);
                    prefs.edit().putString("unknown", UsageData.prepend(unknown(), item).toString()).apply();
                }
                if (enabled("remember") && result != UsageData.Result.TIMEOUT) {
                    JSONObject item = UsageData.entry(time, text, reply, result, listen, route);
                    prefs.edit().putString("history", UsageData.prepend(history(), item).toString()).apply();
                }
                if (enabled("widgetReply") && (result == UsageData.Result.OK || result == UsageData.Result.FAILED)) {
                    pendingReply = UsageData.clip(reply);
                    replyRevision = token;
                }
            } catch (JSONException ignored) { }
        });
    }

    void publishReply() {
        if (pendingReply != null && replyRevision == revision && enabled("widgetReply")) {
            VoiceWidgetProvider.showReply(app, pendingReply);
        }
        pendingReply = null;
    }
}
