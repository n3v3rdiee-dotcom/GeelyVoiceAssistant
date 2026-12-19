package com.geely.voiceassistant;

import com.geely.voiceassistant.store.BackupCodec;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;

public class BackupCodecTest {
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
}
