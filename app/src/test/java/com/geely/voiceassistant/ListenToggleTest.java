package com.geely.voiceassistant;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class ListenToggleTest {
    private final ListenToggle toggle = new ListenToggle();

    @Test public void doublePressDuringModelLoadDoesNotOpenSession() {
        toggle.press(false);
        toggle.press(false);
        assertFalse(toggle.begin(true));
        assertTrue(toggle.begin(false));
    }

    @Test public void pendingButtonTakesPriorityOverWake() {
        toggle.press(false);
        assertFalse(toggle.begin(false));
        assertTrue(toggle.begin(true));
        assertFalse(toggle.begin(true));
        toggle.press(false);
        assertTrue(toggle.cancelled());
        toggle.end();
        assertFalse(toggle.begin(true));
    }

    @Test public void pressCancelsWakeAndNextPressStartsFreshSession() {
        assertTrue(toggle.begin(false));
        toggle.press(false);
        assertTrue(toggle.cancelled());
        toggle.press(false);
        assertTrue(toggle.cancelled());
        toggle.end();
        assertTrue(toggle.begin(true));
        assertFalse(toggle.cancelled());
    }

    @Test public void widgetSuppressesOnlyItsOwnIsland() {
        toggle.press(true);
        assertTrue(toggle.begin(true));
        assertFalse(toggle.showIsland());
        toggle.press(true);
        assertTrue(toggle.cancelled());
        toggle.end();
        assertTrue(toggle.begin(false));
        assertTrue(toggle.showIsland());
    }

    @Test public void widgetRestartDoesNotShowPreviousIsland() {
        toggle.press(false);
        assertTrue(toggle.begin(true));
        assertTrue(toggle.showIsland());
        toggle.press(false);
        toggle.press(true);
        assertFalse(toggle.showIsland());
        toggle.end();
        assertTrue(toggle.begin(true));
        assertFalse(toggle.showIsland());
    }

    @Test public void concurrentWakeAndWidgetNeverCreateTwoSessions() throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 100; i++) {
                ListenToggle state = new ListenToggle();
                var start = new java.util.concurrent.CyclicBarrier(2);
                var voice = pool.submit(() -> { start.await(); return state.begin(false); });
                var widget = pool.submit(() -> { start.await(); state.press(true); return state.begin(true); });
                boolean fromVoice = voice.get(2, java.util.concurrent.TimeUnit.SECONDS);
                assertTrue(fromVoice != widget.get(2, java.util.concurrent.TimeUnit.SECONDS));
                assertTrue(fromVoice == state.cancelled());
                state.end();
                assertTrue(state.begin(false));
            }
        } finally { pool.shutdownNow(); }
    }

    @Test public void normalCompletionReturnsToIdle() {
        toggle.press(false);
        assertTrue(toggle.begin(true));
        toggle.end();
        assertFalse(toggle.begin(true));
        assertTrue(toggle.begin(false));
    }
}
