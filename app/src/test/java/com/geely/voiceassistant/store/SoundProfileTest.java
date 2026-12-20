package com.geely.voiceassistant.store;

import org.json.JSONObject;
import org.junit.Test;
import static com.geely.voiceassistant.store.SettingsStore.gain;
import static org.junit.Assert.*;

public class SoundProfileTest {
    @Test public void scheduleWrapsAndEndIsExclusive() {
        for (int h = 0; h < 24; h++) {
            assertEquals(h >= 22 || h < 7 ? 25 : 50, gain(1, 80, true, h, 22, 7, 50));
            assertEquals(h >= 7 && h < 22 ? 40 : 80, gain(3, 80, true, h, 7, 22, 50));
            assertEquals(100, gain(0, 50, true, h, 7, 7, 50));
        }
    }

    @Test public void nightNeverUnmutesOrBoosts() {
        assertEquals(0, gain(2, 100, true, 0, 22, 7, 100));
        assertEquals(1, gain(3, 1, true, 0, 22, 7, 1));
        assertEquals(100, gain(3, 150, true, 0, 22, 7, 150));
        assertEquals(100, gain(0, 1, false, 0, 22, 7, 50));
    }

    @Test public void oldBackupsWorkAndNewFieldsAreValidated() throws Exception {
        JSONObject prefs = new JSONObject().put("cue_tone", 1);
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT)
                .put("version", BackupCodec.VERSION).put("settings", prefs);
        assertTrue(BackupCodec.valid(root));
        for (String key : new String[]{"night_start","night_end","sound_profile","response_seconds",
                "night_gain","custom_gain","color_results","cloud_level","command_aliases"}) {
            assertTrue(key, BackupCodec.allowedKey(key));
            prefs.put(key, 101);
            assertFalse(key, BackupCodec.valid(root));
            prefs.remove(key);
        }
        prefs.put("night_start", 23).put("response_seconds", 8).put("cloud_level", true)
                .put("sound_profile", 3).put("command_aliases", "{}");
        assertTrue(BackupCodec.valid(root));
        prefs.put("command_aliases", "broken");
        assertFalse(BackupCodec.valid(root));
    }
}
