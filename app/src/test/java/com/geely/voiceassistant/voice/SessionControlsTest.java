package com.geely.voiceassistant.voice;

import org.junit.Test;
import static org.junit.Assert.*;

public class SessionControlsTest {
    @Test public void cueKeepsOriginalLevelAndHasHeadroom() {
        assertEquals(980, Earcons.peak(25));
        assertTrue(Earcons.peak(50) > Earcons.peak(25));
        assertEquals(15680, Earcons.peak(100));
        assertEquals(Earcons.peak(100), Earcons.peak(999));
    }
}
