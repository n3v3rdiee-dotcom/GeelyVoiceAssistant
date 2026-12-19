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

    @Test
    public void closeWakeNameSpellingsStillNeedTheGreeting() {
        Assert.assertTrue(WakeTurn.of("привет джули", "привет джилли").matched);
        Assert.assertTrue(WakeTurn.of("привет джиль", "привет джилли").matched);
        Assert.assertTrue(WakeTurn.of("привет джили", "привет джилли").matched);
        Assert.assertTrue(WakeTurn.of("привет джулли, включи кондиционер", "привет джилли").matched);
        Assert.assertEquals("включи кондиционер",
                WakeTurn.of("привет джулли, включи кондиционер", "привет джилли").suffix);
        Assert.assertFalse(WakeTurn.of("джули", "привет джилли").matched);
        Assert.assertFalse(WakeTurn.of("джиль", "привет джилли").matched);
        Assert.assertFalse(WakeTurn.of("джилли", "привет джилли").matched);
        Assert.assertFalse(WakeTurn.of("привет", "привет джилли").matched);
        Assert.assertFalse(WakeTurn.of("привет джиллинг", "привет джилли").matched);
    }

    @Test public void wakeFeedbackStartsOnceBeforeTheEndpoint() {
        WakeTurn turn = WakeTurn.of("привет джилли", "привет джилли");
        Assert.assertEquals(WakeTurn.Decision.PREVIEW, turn.decide(false, false));
        Assert.assertEquals(WakeTurn.Decision.WAIT, turn.decide(false, true));
        Assert.assertEquals(WakeTurn.Decision.LISTEN, turn.decide(true, true));
    }

    @Test public void partialCommandsCannotExecute() {
        WakeTurn turn = WakeTurn.of("привет джилли выключи климат", "привет джилли");
        Assert.assertEquals(WakeTurn.Decision.PREVIEW, turn.decide(false, false));
        Assert.assertEquals(WakeTurn.Decision.WAIT, turn.decide(false, true));
        Assert.assertEquals(WakeTurn.Decision.COMMAND, turn.decide(true, true));
        Assert.assertEquals(WakeTurn.Decision.COMMAND, turn.decide(true, false));
        Assert.assertEquals("выключи климат", turn.suffix);
    }

    @Test public void revokedMatchCancelsWithoutDispatching() {
        for (String heard : new String[]{"", "привет", "выключи климат"}) {
            WakeTurn turn = WakeTurn.of(heard, "привет джилли");
            Assert.assertEquals(WakeTurn.Decision.WAIT, turn.decide(false, true));
            Assert.assertEquals(WakeTurn.Decision.CANCEL, turn.decide(true, true));
            Assert.assertEquals(WakeTurn.Decision.WAIT, turn.decide(true, false));
        }
    }
}
