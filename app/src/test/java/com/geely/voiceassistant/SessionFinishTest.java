package com.geely.voiceassistant;

import org.junit.Assert;
import org.junit.Test;

public class SessionFinishTest {
    @Test
    public void cleanupRunsAfterCommandFailure() {
        final boolean[] ended = {false};
        final boolean[] audioEnded = {false};
        try {
            SessionFinish.run(
                    () -> {
                        throw new IllegalStateException("command failed");
                    },
                    () -> {
                        ended[0] = true;
                        audioEnded[0] = true;
                    });
            Assert.fail("command failure should leave the wrapper");
        } catch (IllegalStateException error) {
            Assert.assertEquals("command failed", error.getMessage());
        }
        Assert.assertTrue(ended[0]);
        Assert.assertTrue(audioEnded[0]);
    }

    @Test
    public void cleanupRunsAfterSuccess() {
        final boolean[] cleaned = {false};
        SessionFinish.run(() -> { }, () -> cleaned[0] = true);
        Assert.assertTrue(cleaned[0]);
    }
}
