package com.geely.voiceassistant;

import org.junit.Test;
import static org.junit.Assert.*;

public class EngineRetryTest {
    @Test public void persistentFailureDoesNotReloadOnEveryFrame() {
        EngineRetry retry = new EngineRetry();
        int attempts = 0;
        for (int ms = 0; ms < 60000; ms += 100) {
            if (!retry.due(ms)) continue;
            attempts++;
            retry.failed(ms);
        }
        // 0, 1, 3, 7, then every five seconds through 57.
        assertEquals(14, attempts);
    }

    @Test public void successResetsDelayAndFirstRecoveryIsImmediate() {
        EngineRetry retry = new EngineRetry();
        assertTrue(retry.due(0));
        retry.failed(100);
        assertFalse(retry.due(1099));
        assertTrue(retry.due(1100));
        retry.failed(1100);
        assertFalse(retry.due(3099));
        retry.ready();
        assertTrue(retry.due(1200));
        retry.failed(1200);
        assertTrue(retry.due(2200));
    }
}
