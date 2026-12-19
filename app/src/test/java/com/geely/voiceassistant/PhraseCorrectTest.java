package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.PhraseCorrect;
import java.util.Arrays;
import org.junit.Assert;
import org.junit.Test;

public class PhraseCorrectTest {
    @Test public void knownMistakeBecomesTheCommandWord() {
        Assert.assertEquals("подогрев лобового",
                PhraseCorrect.fix("падагрев лабового", Arrays.asList("подогрев лобового")));
    }

    @Test public void nearPhraseMapsToTheOnlyCloseCommand() {
        Assert.assertEquals("включи кондиционер",
                PhraseCorrect.fix("включи кондиционе", Arrays.asList("включи кондиционер", "выключи фары")));
    }

    @Test public void duplicateVocabularyDoesNotHideTheOnlyNearCommand() {
        Assert.assertEquals("включи кондиционер",
                PhraseCorrect.fix("включи кондиционе",
                        Arrays.asList("включи кондиционер", "включи кондиционер", "выключи кондиционер")));
    }

    @Test public void differentFanLevelsAreNotTreatedAsTheSameCommand() {
        Assert.assertEquals("вентилятор 4",
                PhraseCorrect.fix("вентилятор 4", Arrays.asList("вентилятор 4", "вентилятор 5")));
    }
}
