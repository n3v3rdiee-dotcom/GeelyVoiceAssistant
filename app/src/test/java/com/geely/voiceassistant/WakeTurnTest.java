package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.WakeTurn;
import org.junit.Assert;
import org.junit.Test;

public class WakeTurnTest {
    @Test
    public void keepsTheCommandAfterTheWakePhrase() {
        WakeTurn turn = WakeTurn.of("Привет Джилли, включи кондиционер", "привет джилли");
        Assert.assertTrue(turn.matched);
        Assert.assertEquals("включи кондиционер", turn.suffix);
    }

    @Test
    public void wakeAloneHasAnEmptySuffix() {
        WakeTurn turn = WakeTurn.of("привет джилли", "привет джилли");
        Assert.assertTrue(turn.matched);
        Assert.assertEquals("", turn.suffix);
    }

    @Test
    public void otherSpeechDoesNotMatch() {
        WakeTurn turn = WakeTurn.of("включи кондиционер", "привет джилли");
        Assert.assertFalse(turn.matched);
        Assert.assertEquals("", turn.suffix);
    }
}
