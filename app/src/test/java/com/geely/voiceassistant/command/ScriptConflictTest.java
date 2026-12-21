package com.geely.voiceassistant.command;

import org.junit.Test;
import static org.junit.Assert.*;

public class ScriptConflictTest {
    @Test public void compareNormalizedPhrasesExceptCurrentRecord() {
        assertTrue(CommandRouter.sameScript("щетки вверх", null, "a", " Щётки вверх! "));
        assertFalse(CommandRouter.sameScript("щетки вверх", "a", "a", "Щётки вверх"));
        assertTrue(CommandRouter.sameScript("щетки вверх", "b", "a", "Щётки вверх"));
        assertFalse(CommandRouter.sameScript("щетки вверх", null, "a", "Щётки вниз"));
    }
}
