package com.geely.voiceassistant.voice;

import static org.junit.Assert.*;
import org.junit.Test;

public class DuckingTest {
    @Test public void sliderNeverMutesAndPreservesOriginalDefault() {
        VolumeHold hold = new VolumeHold();
        for (int level = 2; level <= 255; level++) {
            assertEquals(Math.max(1, level / 3), hold.lower(level, 0, 67));
            int last = level;
            for (int percent = 10; percent <= 90; percent++) {
                int lowered = hold.lower(level, 0, percent);
                assertTrue(lowered >= 1 && lowered <= last);
                assertEquals(level, hold.release(lowered));
                last = lowered;
            }
        }
    }

    @Test public void fmRetryOnlyForUnchangedOriginalInActiveSession() {
        VolumeHold hold = new VolumeHold();
        for (int i = 0; i < 3; i++) {
            assertEquals(4, hold.lower(12, 0));
            assertEquals(4, hold.retryTarget(12, 12));
            assertEquals(-1, hold.retryTarget(4, 12));
            assertEquals(-1, hold.retryTarget(12, 7));
            assertEquals(-1, hold.retryTarget(12, 0));
            assertEquals(12, hold.release(4));
            assertEquals(-1, hold.retryTarget(12, 12));
        }
    }

    @Test public void leaveManualChangesAlone() {
        VolumeHold hold = new VolumeHold();
        assertEquals(6, hold.lower(12, 0, 50));
        assertEquals(-1, hold.release(7));
        assertEquals(-1, hold.lower(0, 0, 90));
    }
}
