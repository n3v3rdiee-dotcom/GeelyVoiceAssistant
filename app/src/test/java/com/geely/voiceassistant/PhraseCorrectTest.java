package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.PhraseCorrect;
import org.junit.Assert;
import org.junit.Test;

public class PhraseCorrectTest {
    @Test public void knownMistakeBecomesTheCommandWord() {
        Assert.assertEquals("подогрев лобового",
                PhraseCorrect.fix("падагрев лабового"));
    }

    @Test public void knownTruncationIsRepaired() {
        Assert.assertEquals("включи кондиционер",
                PhraseCorrect.fix("включи кондиционе"));
    }

    @Test public void noGuessingActionOrZone() {
        for (String phrase : new String[]{"выключи климат", "включи подогрев руля",
                "не открывай люк", "открой заднее правое окно"}) {
            Assert.assertEquals(phrase, PhraseCorrect.fix(phrase));
        }
    }

    @Test public void differentFanLevelsAreNotTreatedAsTheSameCommand() {
        Assert.assertEquals("вентилятор 4",
                PhraseCorrect.fix("вентилятор 4"));
    }
}
