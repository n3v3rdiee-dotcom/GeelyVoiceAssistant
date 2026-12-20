package com.geely.voiceassistant;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class AssistantFeedbackTest {
    @Test public void suggestOnlyNearMissesWithoutNegation() {
        CommandGuide guide = new CommandGuide();
        guide.add("Климат", "включи кондиционер");
        assertEquals("включи кондиционер", guide.suggestion("включи кондиционир"));
        assertEquals("", guide.suggestion("включи кондиционер"));
        assertEquals("", guide.suggestion("не включи кондиционер"));
        assertEquals("", guide.suggestion("другая фраза"));
    }

    @Test public void oldWakeEventsAreNotZeroDurationMeasurements() throws Exception {
        JSONObject stats = new JSONObject().put("wake", 98);
        UsageData.activation(stats, 20);
        UsageData.activation(stats, 40);
        assertEquals(100, stats.getInt("wake"));
        assertTrue(UsageData.summary(stats).contains("последняя 40 мс · средняя 30 мс"));
    }

    @Test public void wakeChecksAreNewestFirstAndBounded() throws Exception {
        JSONArray checks = UsageData.list("broken");
        for (int i = 0; i < 25; i++) checks = UsageData.prepend(checks, i, 10);
        assertEquals(10, checks.length());
        assertEquals(24, checks.getInt(0));
        assertEquals(15, checks.getInt(9));
    }
}
