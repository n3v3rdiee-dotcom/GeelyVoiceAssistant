package com.geely.voiceassistant.car;

import org.junit.Test;
import static org.junit.Assert.*;

public class VehiclePhraseTest {
    @Test public void rejectNegativeQuestionsAlternativesAndIncompleteRequests() {
        for (String words : new String[]{"не открывай багажник", "не закрывай окно", "открой нет не надо",
                "как открыть люк", "открой окно или багажник", "открой", "включи кондиционер или обогрев",
                "как включить кондиционер", "как выключить подогрев лобового стекла",
                "можно ли включить кондиционер", "не включай кондиционер", "открой багажник нет не надо"})
            assertNull(words, CarCatalog.match(words, null));
    }
}
