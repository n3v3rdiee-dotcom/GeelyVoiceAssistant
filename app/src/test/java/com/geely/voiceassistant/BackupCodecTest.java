package com.geely.voiceassistant;

import com.geely.voiceassistant.store.BackupCodec;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;

public class BackupCodecTest {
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
}
