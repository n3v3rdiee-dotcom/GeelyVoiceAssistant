package com.geely.voiceassistant.car;

import org.junit.Test;
import static org.junit.Assert.*;

public class VehiclePhraseTest {
    @Test public void foldingAlwaysTargetsThePairWithTheCorrectDirection() {
        for (String verb : new String[]{"сложи", "сложить", "разложи", "разложить"}) {
            for (String noun : new String[]{"зеркало", "зеркала"}) {
                String phrase = verb + " " + noun;
                CarCatalog.Action action = CarCatalog.match(phrase, null);
                assertNotNull(phrase, action);
                assertEquals(CarIds.FOLD_MIRROR, action.property);
                assertEquals(0, action.area);
                assertEquals(verb.startsWith("раз") ? 0 : 1, action.intTarget);
            }
        }
    }

    @Test public void mirrorAliasRequiresAnUnqualifiedFoldingCommand() {
        for (String phrase : new String[]{"зеркало", "сложи левое зеркало", "разложить правое зеркало",
                "не сложи зеркало", "найди зеркало", "сложи или разложи зеркало"})
            assertNull(phrase, CarCatalog.match(phrase, null));
        assertEquals(CarIds.DEFROST_REAR, CarCatalog.match("включи подогрев зеркал", null).property);
    }

    @Test public void rejectNegativeQuestionsAlternativesAndIncompleteRequests() {
        for (String words : new String[]{"не открывай багажник", "не закрывай окно", "открой нет не надо",
                "как открыть люк", "открой окно или багажник", "открой", "включи кондиционер или обогрев",
                "как включить кондиционер", "как выключить подогрев лобового стекла",
                "можно ли включить кондиционер", "не включай кондиционер", "открой багажник нет не надо"})
            assertNull(words, CarCatalog.match(words, null));
    }
}
