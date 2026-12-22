package com.geely.voiceassistant;

import com.geely.voiceassistant.store.BackupCodec;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;

public class BackupCodecTest {
    @Test public void effectSettingsValidateAndSurviveExport() throws Exception {
        for (String key : new String[]{"echo_cancel", "noise_suppress"}) {
            JSONObject settings = new JSONObject().put(key, false);
            JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT)
                    .put("version", 1).put("settings", settings);
            Assert.assertTrue(BackupCodec.valid(root));
            for (int mode = 0; mode <= 2; mode++) {
                settings.put(key + "_mode", mode);
                Assert.assertTrue(BackupCodec.valid(root));
                Assert.assertEquals(mode, BackupCodec.allowedSettings(settings).getInt(key + "_mode"));
            }
            for (Object bad : new Object[]{-1, 3, true, "1", 1.5}) {
                settings.put(key + "_mode", bad);
                Assert.assertFalse(BackupCodec.valid(root));
            }
        }
    }

    @Test public void obsoleteDuckControlsNeverOverrideTheSavedMode() throws Exception {
        for (String mode : new String[]{"duck", "pause", "off"}) {
            for (boolean experimental : new boolean[]{false, true}) {
                JSONObject settings = new JSONObject().put("other_audio_mode", mode)
                        .put("experimental_duck", experimental).put("duck_percent", 67);
                Assert.assertTrue(BackupCodec.valid(new JSONObject().put("format", BackupCodec.FORMAT)
                        .put("version", 1).put("settings", settings)));
                JSONObject restored = BackupCodec.allowedSettings(settings);
                Assert.assertEquals(mode, restored.getString("other_audio_mode"));
                Assert.assertFalse(restored.has("experimental_duck"));
                Assert.assertFalse(restored.has("duck_percent"));
            }
        }
    }

    @Test public void previousProfileWithScriptsAliasesAndWidgetStillValid() throws Exception {
        JSONObject settings = new JSONObject().put("experimental_duck", true)
                .put("command_aliases", new JSONObject().put("холодно", "включи обогрев").toString());
        JSONObject script = new JSONObject().put("id", "s1").put("phrase", "начинаем поездку")
                .put("steps", new JSONArray().put("домой").put("плей"));
        JSONObject profile = new JSONObject().put("format", BackupCodec.FORMAT).put("version", 1)
                .put("settings", settings).put("scripts", new JSONArray().put(script))
                .put("gva_widget", new JSONObject().put("opacity", 80));
        JSONObject imported = new JSONObject(profile.toString());
        Assert.assertTrue(BackupCodec.valid(imported));
        Assert.assertEquals(settings.getString("command_aliases"),
                BackupCodec.allowedSettings(imported.getJSONObject("settings")).getString("command_aliases"));
        Assert.assertEquals(2, imported.getJSONArray("scripts").getJSONObject(0).getJSONArray("steps").length());
        Assert.assertEquals(80, imported.getJSONObject("gva_widget").getInt("opacity"));
    }

    @Test
    public void malformedPreferenceTypesCannotReachSharedPreferences() throws Exception {
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("version", 1);
        for (String key : new String[] {"wake_enabled", "module_car", "phonebook_profile",
                "listen_timeout_ms", "disabled_functions", "wake_phrase", "default_app_player"}) {
            root.put("settings", new JSONObject().put(key, new JSONObject()));
            Assert.assertFalse(key, BackupCodec.valid(root));
        }
        JSONObject prefs = new JSONObject().put("disabled_functions", new JSONArray().put(3));
        root.put("settings", prefs);
        Assert.assertFalse(BackupCodec.valid(root));
        prefs.put("disabled_functions", new JSONArray().put("climate"));
        prefs.put("module_order", "player,car").put("module_car", false).put("result_delay_ms", 0);
        Assert.assertTrue(BackupCodec.valid(root));
        prefs.put("result_delay_ms", 4294967296L);
        Assert.assertFalse(BackupCodec.valid(root));
    }

    @Test
    public void damagedBackupIsRejected() throws Exception {
        Assert.assertFalse(BackupCodec.valid(null));
        Assert.assertFalse(BackupCodec.valid(new JSONObject("{\"format\":\"other\",\"version\":1}")));
        Assert.assertFalse(BackupCodec.valid(new JSONObject("{\"format\":\"geely-voice-assistant-backup\"}")));
        Assert.assertFalse(BackupCodec.valid(new JSONObject(
                "{\"format\":\"geely-voice-assistant-backup\",\"version\":1,\"settings\":\"nope\"}")));
        Assert.assertFalse(BackupCodec.valid(new JSONObject(
                "{\"format\":\"geely-voice-assistant-backup\",\"version\":1,\"scripts\":{}}")));
        Assert.assertFalse(BackupCodec.valid(new JSONObject(
                "{\"format\":\"geely-voice-assistant-backup\",\"version\":1,\"scripts\":[\"broken\"]}")));
    }

    @Test
    public void validBackupKeepsOnlyAllowlistedKeys() throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", BackupCodec.FORMAT);
        root.put("version", BackupCodec.VERSION);
        JSONObject settings = new JSONObject();
        settings.put("wake_phrase", "привет джилли");
        settings.put("module_car", true);
        settings.put("default_app_player", "com.example.player");
        settings.put("injected", "drop-me");
        root.put("settings", settings);
        root.put("scripts", new JSONArray());
        Assert.assertTrue(BackupCodec.valid(root));
        JSONObject kept = BackupCodec.allowedSettings(settings);
        Assert.assertEquals("привет джилли", kept.getString("wake_phrase"));
        Assert.assertTrue(kept.getBoolean("module_car"));
        Assert.assertEquals("com.example.player", kept.getString("default_app_player"));
        Assert.assertFalse(kept.has("injected"));
        Assert.assertFalse(BackupCodec.allowedKey("module_unknown"));
    }

    @Test
    public void oldBackupStillValidAndSpeechEngineIsIgnored() throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", BackupCodec.FORMAT);
        root.put("version", BackupCodec.VERSION);
        JSONObject settings = new JSONObject();
        settings.put("wake_phrase", "привет джилли");
        settings.put("speech_engine", "vosk");
        root.put("settings", settings);
        Assert.assertTrue(BackupCodec.valid(root));
        JSONObject kept = BackupCodec.allowedSettings(settings);
        Assert.assertEquals("привет джилли", kept.getString("wake_phrase"));
        Assert.assertFalse(kept.has("speech_engine"));
        Assert.assertFalse(BackupCodec.allowedKey("speech_engine"));
    }

    @Test
    public void audioChannelIsAnIntegerSetting() throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", BackupCodec.FORMAT);
        root.put("version", BackupCodec.VERSION);
        root.put("settings", new JSONObject().put("audio_channel", 3));
        Assert.assertTrue(BackupCodec.valid(root));
        Assert.assertTrue(BackupCodec.allowedKey("audio_channel"));
        root.put("settings", new JSONObject().put("audio_channel", "music"));
        Assert.assertFalse(BackupCodec.valid(root));
    }

    @Test
    public void islandScaleIsAnIntegerSetting() throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", BackupCodec.FORMAT);
        root.put("version", BackupCodec.VERSION);
        root.put("settings", new JSONObject().put("island_scale_percent", 150));
        Assert.assertTrue(BackupCodec.valid(root));
        Assert.assertTrue(BackupCodec.allowedKey("island_scale_percent"));
        root.put("settings", new JSONObject().put("island_scale_percent", "large"));
        Assert.assertFalse(BackupCodec.valid(root));
    }

    @Test public void cloudOpacitySupportsNewDefaultAndLegacyProfiles() throws Exception {
        JSONObject prefs = new JSONObject();
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("version", BackupCodec.VERSION)
                .put("settings", prefs);
        for (int opacity : new int[]{0, 20, 40, 100}) {
            prefs.put("cloud_opacity", opacity);
            Assert.assertTrue(BackupCodec.valid(root));
            Assert.assertEquals(opacity, BackupCodec.allowedSettings(prefs).getInt("cloud_opacity"));
        }
        for (Object invalid : new Object[]{-1, 101, "20"}) {
            prefs.put("cloud_opacity", invalid);
            Assert.assertFalse(BackupCodec.valid(root));
        }
    }

    @Test public void extendedPreferencesAreStrictlyTyped() throws Exception {
        JSONObject settings = new JSONObject().put("cloud_animate", true).put("cloud_position", 2)
                .put("cloud_opacity", 40).put("favorite_phrases", "[\"Температура\"]");
        JSONObject widget = new JSONObject().put("theme", 3).put("opacity", -1).put("compact", false);
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("version", 1)
                .put("settings", settings).put("gva_widget", widget)
                .put("screen_appearance", new JSONObject().put("accent", 2).put("large", true))
                .put("updates", new JSONObject().put("previews", true));
        Assert.assertTrue(BackupCodec.valid(root));
        widget.put("theme", 4);
        Assert.assertFalse(BackupCodec.valid(root));
        widget.put("theme", 2).put("shortcut", "1");
        Assert.assertFalse(BackupCodec.valid(root));
        widget.remove("shortcut");
        settings.put("cloud_position", 3);
        Assert.assertFalse(BackupCodec.valid(root));
        settings.put("cloud_position", 0).put("favorite_phrases", "[1]");
        Assert.assertFalse(BackupCodec.valid(root));
    }

    @Test public void localConsentAndLastReplyCannotBeRestoredFromFile() throws Exception {
        JSONObject settings = new JSONObject().put("last_result", "private").put("history", "secret")
                .put("widgetReply", true).put("remember", true).put("measure", true).put("wake_enabled", true);
        Assert.assertEquals(1, BackupCodec.allowedSettings(settings).length());
        Assert.assertTrue(BackupCodec.allowedSettings(settings).getBoolean("wake_enabled"));
    }
}
