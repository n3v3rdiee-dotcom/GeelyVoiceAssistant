package com.geely.voiceassistant.voice;

import com.geely.voiceassistant.store.BackupCodec;
import com.geely.voiceassistant.store.SettingsStore;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class EarconsTest {
    @Test public void everySelectionProducesItsOwnShortSignalWithoutClicksOrClipping() {
        Set<Integer> signatures = new HashSet<>();
        for (int tone = 0; tone < SettingsStore.CUE_COUNT; tone++) {
            short[] signal = Earcons.render(tone, 100);
            assertTrue(signal.length <= Earcons.RATE / 5);
            assertEquals(0, signal[0]);
            assertEquals(0, signal[signal.length - 1]);
            int peak = 0;
            for (short sample : signal) peak = Math.max(peak, Math.abs((int) sample));
            assertTrue(peak > 8000 && peak <= Earcons.peak(100));
            signatures.add(Arrays.hashCode(signal));
        }
        assertEquals(SettingsStore.CUE_COUNT, signatures.size());
    }

    @Test public void changingVolumePreservesTheWaveform() {
        for (int tone = 0; tone < SettingsStore.CUE_COUNT; tone++) {
            short[] loud = Earcons.render(tone, 100);
            short[] quiet = Earcons.render(tone, 50);
            assertEquals(loud.length, quiet.length);
            for (int i = 0; i < loud.length; i++) assertEquals(loud[i] / 4.0, quiet[i], 0.7);
        }
    }

    @Test public void backupsAcceptOnlyKnownToneIds() throws Exception {
        JSONObject prefs = new JSONObject();
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT)
                .put("version", BackupCodec.VERSION).put("settings", prefs);
        for (int id = -1; id <= SettingsStore.CUE_COUNT; id++) {
            for (String key : new String[]{"cue_tone", "success_tone", "failure_tone"}) {
                prefs.put(key, id);
                assertEquals(id >= 0 && id < SettingsStore.CUE_COUNT, BackupCodec.valid(root));
                prefs.remove(key);
            }
        }
    }
}
