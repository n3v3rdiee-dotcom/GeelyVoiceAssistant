package com.geely.voiceassistant;

import com.geely.voiceassistant.car.ProbeRetry;
import org.junit.Assert;
import org.junit.Test;

public class MissingEcarxProbeCacheTest {
    @Test
    public void missingProbeIsCachedUntilTheRetryInterval() {
        ProbeRetry cache = new ProbeRetry(ProbeRetry.DEFAULT_GAP_MS);
        Assert.assertTrue(cache.allow(0));
        cache.fail(0);
        Assert.assertFalse(cache.allow(1));
        Assert.assertFalse(cache.allow(ProbeRetry.DEFAULT_GAP_MS - 1));
        Assert.assertTrue(cache.allow(ProbeRetry.DEFAULT_GAP_MS));
    }
}
