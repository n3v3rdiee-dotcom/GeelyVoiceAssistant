package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.StopListen;
import org.junit.Assert;
import org.junit.Test;

public class StopListenTest {
    @Test public void stopPhrasesEndListening() {
        Assert.assertTrue(StopListen.matches("стоп"));
        Assert.assertTrue(StopListen.matches("Хватит"));
        Assert.assertTrue(StopListen.matches("отмена"));
        Assert.assertTrue(StopListen.matches("замолчи"));
        Assert.assertTrue(StopListen.matches("прекрати"));
    }

    @Test public void rangeQuestionIsNotAStopPhrase() {
        Assert.assertFalse(StopListen.matches("на сколько хватит бензина"));
        Assert.assertFalse(StopListen.matches("включи кондиционер"));
    }
}
