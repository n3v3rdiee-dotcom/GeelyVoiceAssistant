package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.PollGate;
import org.junit.Assert;
import org.junit.Test;

public class PollGateTest {
    @Test
    public void pollRunsOncePerInterval() {
        PollGate gate = new PollGate(500);
        Assert.assertTrue(gate.due(1000));
        Assert.assertFalse(gate.due(1200));
        Assert.assertFalse(gate.due(1499));
        Assert.assertTrue(gate.due(1500));
    }
}
