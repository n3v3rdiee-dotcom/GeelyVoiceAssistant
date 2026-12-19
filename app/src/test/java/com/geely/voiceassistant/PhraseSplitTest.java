package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.List;
import org.junit.Assert;
import org.junit.Test;

public class PhraseSplitTest {
    @Test
    public void splitsAtMostFiveCommands() {
        List<String> commands = PhraseSplit.split("открой браузер и пауза потом громче затем тише и дальше и ещё");
        Assert.assertEquals(5, commands.size());
        Assert.assertEquals("открой браузер", commands.get(0));
    }

    @Test
    public void findsWakePhraseInsidePartialText() {
        Assert.assertTrue(PhraseSplit.containsPhrase("ну ассистент слушай", "ассистент"));
    }

    @Test
    public void findsDefaultWakePhrase() {
        Assert.assertTrue(PhraseSplit.containsPhrase("привет джилли", "привет джилли"));
        Assert.assertTrue(PhraseSplit.containsPhrase("ну привет джилли слушай", "привет джилли"));
    }

    @Test
    public void wakePhraseNeedsWordBoundaries() {
        Assert.assertFalse(PhraseSplit.containsPhrase("джиллинг", "джилли"));
        Assert.assertFalse(PhraseSplit.containsPhrase("ассистентом", "ассистент"));
        Assert.assertTrue(PhraseSplit.containsNormalizedPhrase("ну привет джилли", "привет джилли"));
    }
}
