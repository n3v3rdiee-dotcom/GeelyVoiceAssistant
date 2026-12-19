package com.geely.voiceassistant;

import com.geely.voiceassistant.car.ProbeRetry;
import org.junit.Assert;
import org.junit.Test;

public class ProbeRetryTest {
    @Test
    public void failedProbeWaitsForTheInterval() {
        ProbeRetry retry = new ProbeRetry(15000);
        Assert.assertTrue(retry.allow(1000));
        retry.fail(1000);
        Assert.assertFalse(retry.allow(2000));
        Assert.assertFalse(retry.allow(15999));
        Assert.assertTrue(retry.allow(16000));
        retry.ok();
        Assert.assertTrue(retry.allow(16001));
    }
}
