package com.geely.voiceassistant.voice;

import org.junit.Test;
import static org.junit.Assert.*;

public class SessionControlsTest {
    @Test public void duckRestoresExactlyOnce() {
        VolumeHold hold = new VolumeHold();
        assertEquals(4, hold.lower(14, 0));
        assertEquals(14, hold.release(4));
        assertEquals(-1, hold.release(4));
    }
    @Test public void driverChangesTakePriority() {
        VolumeHold hold = new VolumeHold();
        hold.lower(15, 0);
        assertEquals(-1, hold.release(6));
        assertEquals(-1, hold.release(5));
        hold.lower(15, 0);
        assertEquals(-1, hold.release(0));
    }
    @Test public void neverRaisesOrMutesQuietStream() {
        VolumeHold hold = new VolumeHold();
        assertEquals(-1, hold.lower(0, 0));
        assertEquals(-1, hold.lower(1, 0));
        assertEquals(1, hold.lower(2, 0));
        assertEquals(4, hold.lower(8, 4));
    }
    @Test public void cueKeepsOriginalLevelAndHasHeadroom() {
        assertEquals(980, Earcons.peak(25));
        assertTrue(Earcons.peak(50) > Earcons.peak(25));
        assertEquals(15680, Earcons.peak(100));
        assertEquals(Earcons.peak(100), Earcons.peak(999));
    }
}
