package com.geely.voiceassistant;

import org.junit.Assert;
import org.junit.Test;

public class SpeechLogTest {
    @Test
    public void releaseBuildHidesRecognizedSpeech() {
        Assert.assertTrue(SpeechLog.includeText(true));
        Assert.assertFalse(SpeechLog.includeText(false));
        Assert.assertEquals("привет джилли", SpeechLog.partial(true, "привет джилли"));
        Assert.assertEquals("", SpeechLog.partial(false, "привет джилли"));
    }
}
