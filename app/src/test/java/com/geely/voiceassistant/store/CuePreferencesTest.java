package com.geely.voiceassistant.store;

import com.geely.voiceassistant.store.SettingsStore.Cue;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class CuePreferencesTest {
    @Test public void keysAreIndependentAndActivationUsesTwoNotes() {
        assertEquals(2, Cue.START.defaultTone);
        assertEquals("earcons_enabled", Cue.START.enabledKey);
        assertEquals("cue_volume", Cue.START.volumeKey);
        assertEquals("cue_tone", Cue.START.toneKey);
        Set<String> keys = new HashSet<>();
        for (Cue cue : Cue.values()) {
            assertTrue(cue.defaultTone >= 0 && cue.defaultTone < SettingsStore.CUE_COUNT);
            for (String key : new String[]{cue.toneKey, cue.volumeKey, cue.enabledKey}) {
                assertTrue(keys.add(key));
                assertTrue(BackupCodec.allowedKey(key));
            }
        }
    }

    @Test public void backupsKeepIndividualLevelsAndValidateTypes() throws Exception {
        JSONObject prefs = new JSONObject().put("cue_tone", 1).put("cue_volume", 75);
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT)
                .put("version", BackupCodec.VERSION).put("settings", prefs);
        assertTrue(BackupCodec.valid(root));
        for (Cue cue : Cue.values()) {
            prefs.put(cue.enabledKey, "false");
            assertFalse(BackupCodec.valid(root));
            prefs.put(cue.enabledKey, false);
            for (int percent : new int[]{0, 1, 100, 101}) {
                prefs.put(cue.volumeKey, percent);
                assertEquals(percent >= 1 && percent <= 100, BackupCodec.valid(root));
            }
            prefs.put(cue.volumeKey, 20 + cue.ordinal());
        }
        JSONObject restored = BackupCodec.allowedSettings(prefs);
        for (Cue cue : Cue.values()) assertEquals(20 + cue.ordinal(), restored.getInt(cue.volumeKey));
    }
}
