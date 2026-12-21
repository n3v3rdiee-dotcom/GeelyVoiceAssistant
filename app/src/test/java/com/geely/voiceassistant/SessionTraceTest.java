package com.geely.voiceassistant;

import com.geely.voiceassistant.Diagnostics.Event;
import static org.junit.Assert.*;
import org.junit.Test;
import org.json.JSONObject;

public class SessionTraceTest {
    @Test public void retainFailureAcrossSuccessThenClear() {
        SessionTrace trace = new SessionTrace();
        trace.begin(10);
        trace.add(Event.NO_MATCH, 17);
        trace.add(Event.AUDIO_RELEASED, 29);
        trace.add(Event.SESSION_END, 30);
        String report = trace.report();
        assertTrue(report.contains("+7ms NO_MATCH"));
        assertTrue(report.contains("+19ms AUDIO_RELEASED"));
        trace.begin(80);
        trace.add(Event.COMMAND_OK, 83);
        trace.add(Event.SESSION_END, 90);
        assertEquals(report, trace.report());
        trace.clear();
        assertEquals("", trace.report());
    }

    @Test public void traceBoundedAndNoEventsOutsideSession() {
        SessionTrace trace = new SessionTrace();
        trace.add(Event.COMMAND_FAILED, 1);
        assertEquals("", trace.report());
        trace.begin(2);
        for (int i = 0; i < 1000; i++) trace.add(Event.AUDIO_ERROR, i+3);
        assertTrue(trace.report().split("\n").length <= 42);
        assertTrue(trace.report().contains("+1000ms"));
    }

    @Test public void onlyOneResultPerTurnButNewTurnMayRepeat() {
        SessionFinish.Turn turn = new SessionFinish.Turn();
        assertFalse(turn.claim());
        for (int i=0; i<50; i++) {
            turn.open();
            assertTrue(turn.claim());
            assertFalse(turn.claim());
        }
    }

    @Test public void timingIsOptional() throws Exception {
        assertFalse(UsageData.summary(new JSONObject()).contains("до выполнения"));
        assertTrue(UsageData.summary(new JSONObject().put("lastTotalMs", 1234)).contains("1234 мс"));
    }
}
