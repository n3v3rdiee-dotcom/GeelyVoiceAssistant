package com.geely.voiceassistant.store;

import android.content.Context;
import com.geely.voiceassistant.voice.EffectControl;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Application preferences. Screens write here and never execute commands. */
public final class SettingsStore {
    public static final String FILE = "gva_settings";
    public static final String OTHER_AUDIO_DUCK = "duck";
    public static final String OTHER_AUDIO_PAUSE = "pause";
    public static final String OTHER_AUDIO_OFF = "off";
    public static final String DEFAULT_WAKE_PHRASE = "привет джилли";

    public static final String[] MODULE_IDS = {
            "car", "calls", "browser", "player", "navigation", "scripts", "shortcuts", "yandex"
    };

    private final SharedPreferences prefs;

    public SettingsStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() {
        return prefs;
    }

    public boolean assistantEnabled() {
        return prefs.getBoolean("assistant_enabled", true);
    }

    public void setAssistantEnabled(boolean value) {
        prefs.edit().putBoolean("assistant_enabled", value).apply();
    }

    public boolean wakeEnabled() {
        return prefs.getBoolean("wake_enabled", true);
    }

    public void setWakeEnabled(boolean value) {
        prefs.edit().putBoolean("wake_enabled", value).apply();
    }

    public String wakePhrase() {
        String phrase = prefs.getString("wake_phrase", DEFAULT_WAKE_PHRASE);
        if (phrase == null || phrase.trim().isEmpty()) {
            return DEFAULT_WAKE_PHRASE;
        }
        return phrase.trim();
    }

    public void setWakePhrase(String phrase) {
        prefs.edit().putString("wake_phrase", phrase == null ? "" : phrase.trim()).apply();
    }

    public boolean passengerPause() {
        return prefs.getBoolean("passenger_pause", false);
    }

    public void setPassengerPause(boolean value) {
        prefs.edit().putBoolean("passenger_pause", value).apply();
    }

    public int listenTimeoutMs() {
        return clamp(prefs.getInt("listen_timeout_ms", 8000), 3000, 20000);
    }

    public void setListenTimeoutMs(int value) {
        prefs.edit().putInt("listen_timeout_ms", clamp(value, 3000, 20000)).apply();
    }

    public int resultDelayMs() {
        return clamp(prefs.getInt("result_delay_ms", 0), 0, 2000);
    }

    public void setResultDelayMs(int value) {
        prefs.edit().putInt("result_delay_ms", clamp(value, 0, 2000)).apply();
    }

    public int commandGapMs() {
        return clamp(prefs.getInt("command_gap_ms", 400), 0, 3000);
    }

    public void setCommandGapMs(int value) {
        prefs.edit().putInt("command_gap_ms", clamp(value, 0, 3000)).apply();
    }

    public int noiseMode() { return effectMode("noise_suppress"); }
    public int echoMode() { return effectMode("echo_cancel"); }

    private int effectMode(String key) {
        return EffectControl.mode(prefs.getInt(key + "_mode", -1), prefs.getBoolean(key, true));
    }

    public void setNoiseMode(int mode) { saveEffect("noise_suppress", mode); }
    public void setEchoMode(int mode) { saveEffect("echo_cancel", mode); }

    private void saveEffect(String key, int mode) {
        int value = EffectControl.mode(mode, true);
        prefs.edit().putInt(key + "_mode", value).putBoolean(key, value != EffectControl.OFF).apply();
    }

    public boolean ttsEnabled() {
        return prefs.getBoolean("tts_enabled", false);
    }

    public void setTtsEnabled(boolean value) {
        prefs.edit().putBoolean("tts_enabled", value).apply();
    }

    /** Phone channel is 1. Music channel is 3. Any other stored value is treated as the phone channel. */
    public int audioChannel() {
        return prefs.getInt("audio_channel", 1) == 3 ? 3 : 1;
    }

    public void setAudioChannel(int channel) {
        prefs.edit().putInt("audio_channel", channel == 3 ? 3 : 1).apply();
    }

    /** Percent of the current floating «Слушаю» size. 100 keeps that size. */
    public int islandScalePercent() {
        return clamp(prefs.getInt("island_scale_percent", 100), 100, 200);
    }

    public void setIslandScalePercent(int value) {
        prefs.edit().putInt("island_scale_percent", clamp(value, 100, 200)).apply();
    }

    public static final int DEFAULT_CLOUD_TRANSPARENCY = 80;

    // Keep the 0.7-beta storage format so existing profiles retain their appearance.
    public int cloudOpacity() {
        return clamp(prefs.getInt("cloud_opacity", 100 - DEFAULT_CLOUD_TRANSPARENCY), 0, 100);
    }

    public void setCloudTransparency(int percent) {
        prefs.edit().putInt("cloud_opacity", 100 - clamp(percent, 0, 100)).apply();
    }

    public boolean shortReplies() {
        return prefs.getBoolean("short_replies", false);
    }

    public void setShortReplies(boolean value) {
        prefs.edit().putBoolean("short_replies", value).apply();
    }

    /** duck, pause, or off. Default ducks other audio for the whole listen session. */
    public String otherAudioMode() {
        String mode = prefs.getString("other_audio_mode", OTHER_AUDIO_DUCK);
        if (OTHER_AUDIO_PAUSE.equals(mode) || OTHER_AUDIO_OFF.equals(mode)) {
            return mode;
        }
        return OTHER_AUDIO_DUCK;
    }

    public void setOtherAudioMode(String mode) {
        if (!OTHER_AUDIO_PAUSE.equals(mode) && !OTHER_AUDIO_OFF.equals(mode)) {
            mode = OTHER_AUDIO_DUCK;
        }
        prefs.edit().putString("other_audio_mode", mode).apply();
    }

    public int responseSeconds() { return clamp(prefs.getInt("response_seconds", 0), 0, 8); }
    public boolean colorResults() { return prefs.getBoolean("color_results", false); }
    public int soundGain() {
        return gain(prefs.getInt("sound_profile", 0), prefs.getInt("custom_gain", 100),
                prefs.getBoolean("night_enabled", false), java.time.LocalTime.now().getHour(),
                prefs.getInt("night_start", 22), prefs.getInt("night_end", 7),
                prefs.getInt("night_gain", 50));
    }

    static int gain(int profile, int custom, boolean schedule, int hour, int from, int to, int nightGain) {
        int day = switch (profile) {
            case 1 -> 50;
            case 2 -> 0;
            case 3 -> clamp(custom, 1, 100);
            default -> 100;
        };
        boolean night = from < to ? hour >= from && hour < to : from != to && (hour >= from || hour < to);
        return schedule && night && day > 0 ? Math.max(1, day * clamp(nightGain, 1, 100) / 100) : day;
    }

    public static final int CUE_COUNT = 6;

    public enum Cue {
        START("earcons_enabled", "cue_tone", "cue_volume", 2),
        SUCCESS("success_enabled", "success_tone", "success_volume", 4),
        FAILURE("failure_enabled", "failure_tone", "failure_volume", 3);

        final String enabledKey, toneKey, volumeKey;
        final int defaultTone;

        Cue(String enabledKey, String toneKey, String volumeKey, int defaultTone) {
            this.enabledKey = enabledKey;
            this.toneKey = toneKey;
            this.volumeKey = volumeKey;
            this.defaultTone = defaultTone;
        }
    }

    public int cueTone(Cue cue) {
        return clamp(prefs.getInt(cue.toneKey, cue.defaultTone), 0, CUE_COUNT - 1);
    }

    public void setCueTone(Cue cue, int tone) {
        prefs.edit().putInt(cue.toneKey, clamp(tone, 0, CUE_COUNT - 1)).apply();
    }

    public int cueVolume(Cue cue) {
        return clamp(prefs.getInt(cue.volumeKey, 25), 1, 100);
    }

    public void setCueVolume(Cue cue, int value) {
        prefs.edit().putInt(cue.volumeKey, clamp(value, 1, 100)).apply();
    }

    public boolean cueEnabled(Cue cue) {
        return prefs.getBoolean(cue.enabledKey, cue == Cue.START);
    }

    public void setCueEnabled(Cue cue, boolean enabled) {
        prefs.edit().putBoolean(cue.enabledKey, enabled).apply();
    }

    public int speechVolume() { return clamp(prefs.getInt("speech_volume", 100), 1, 100); }
    public int replyMode() { return clamp(prefs.getInt("reply_mode", 0), 0, 3); }

    public boolean autostart() {
        return prefs.getBoolean("autostart", true);
    }

    public void setAutostart(boolean value) {
        prefs.edit().putBoolean("autostart", value).apply();
    }

    public String lastResult() {
        return prefs.getString("last_result", "");
    }

    public void setLastResult(String value) {
        prefs.edit().putString("last_result", value == null ? "" : value).apply();
    }

    public String carModel() {
        String model = prefs.getString("car_model", "atlas");
        if ("monjaro_test".equals(model)) {
            return "monjaro";
        }
        if ("preface".equals(model) || "monjaro".equals(model) || "other".equals(model)
                || "other_test".equals(model)) {
            return "other_test".equals(model) ? "other" : model;
        }
        return "atlas";
    }

    /** Model used for ECarX routing. The test model follows the Atlas calls. */
    public String effectiveCarModel() {
        String model = carModel();
        return "other".equals(model) ? "atlas" : model;
    }

    public void setCarModel(String model) {
        prefs.edit().putString("car_model", model).apply();
    }

    public boolean moduleEnabled(String id) {
        return prefs.getBoolean("module_" + id, true);
    }

    public void setModuleEnabled(String id, boolean enabled) {
        prefs.edit().putBoolean("module_" + id, enabled).apply();
    }

    public List<String> moduleOrder() {
        String saved = prefs.getString("module_order", "");
        LinkedHashSet<String> order = new LinkedHashSet<String>();
        if (saved != null && !saved.isEmpty()) {
            order.addAll(Arrays.asList(saved.split(",")));
        }
        for (String id : MODULE_IDS) {
            order.add(id);
        }
        order.remove("yandex");
        return new ArrayList<String>(order);
    }

    public boolean functionDisabled(String functionId) {
        return disabledFunctions().contains(functionId);
    }

    public Set<String> disabledFunctions() {
        Set<String> stored = prefs.getStringSet("disabled_functions", null);
        return stored == null ? new LinkedHashSet<String>() : new LinkedHashSet<String>(stored);
    }

    public void setFunctionDisabled(String functionId, boolean disabled) {
        Set<String> next = disabledFunctions();
        if (disabled) {
            next.add(functionId);
        } else {
            next.remove(functionId);
        }
        prefs.edit().putStringSet("disabled_functions", next).apply();
    }

    public String defaultApp(String category) {
        return prefs.getString("default_app_" + category, "");
    }

    public void setDefaultApp(String category, String packageName) {
        prefs.edit().putString("default_app_" + category, packageName == null ? "" : packageName).apply();
    }

    public int phonebookProfile() {
        return prefs.getInt("phonebook_profile", 0);
    }

    public void setPhonebookProfile(int profile) {
        prefs.edit().putInt("phonebook_profile", profile == 1 ? 1 : 0).apply();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
