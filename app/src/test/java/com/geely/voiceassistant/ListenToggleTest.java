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

    @Test public void normalCompletionReturnsToIdle() {
        toggle.press(false);
        assertTrue(toggle.begin(true));
        toggle.end();
        assertFalse(toggle.begin(true));
        assertTrue(toggle.begin(false));
    }
}
