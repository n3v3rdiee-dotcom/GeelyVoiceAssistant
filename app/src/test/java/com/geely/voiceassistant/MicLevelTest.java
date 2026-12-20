package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.PcmStats;
import com.geely.voiceassistant.voice.MicRetry;
import org.junit.Assert;
import org.junit.Test;

public class MicLevelTest {
    @Test
    public void measuresPeakRmsAndZeroBuffers() {
        PcmStats silence = PcmStats.of(new short[] {0, 0, 0, 0}, 4);
        Assert.assertTrue(silence.zero);
        Assert.assertEquals(0, silence.peak);
        Assert.assertEquals(0, silence.rms);

        PcmStats tone = PcmStats.of(new short[] {0, 300, -400, 0}, 4);
        Assert.assertFalse(tone.zero);
        Assert.assertEquals(400, tone.peak);
        Assert.assertEquals(250, tone.rms);
    }

    @Test
    public void rateLimitsRetries() {
        MicRetry retry = new MicRetry(1000);
        Assert.assertTrue(retry.allow(10));
        retry.fail(10);
        Assert.assertFalse(retry.allow(500));
        Assert.assertTrue(retry.allow(1010));
        retry.ok();
        Assert.assertTrue(retry.allow(1011));
    }
}
