package com.geely.voiceassistant.command;

import static org.junit.Assert.*;
import java.time.LocalDateTime;
import org.junit.Test;

public class BetaCommandsTest {
    @Test public void percentagesRequireTheEntireAmount() {
        assertEquals(Integer.valueOf(50), MediaLevel.parse("громкость наполовину"));
        assertEquals(Integer.valueOf(42), MediaLevel.parse("установи громкость на сорок два процента"));
        assertEquals(Integer.valueOf(100), MediaLevel.parse("громкость сто процентов"));
        assertEquals(Integer.valueOf(0), MediaLevel.parse("громкость 0"));
        assertNull(MediaLevel.parse(com.geely.voiceassistant.voice.PhraseSplit.split("громкость -100%").get(0)));
        for (String invalid : new String[]{"громкость 101", "громкость минус пять", "громкость двадцать сто",
                "громкость 2 5", "тише", "пауза", "громкость 50 процентов климата", "громкость -1"}) {
            assertNull(invalid, MediaLevel.parse(invalid));
        }
    }

    @Test public void muteRestoresOnlyKnownLevelsAndRespectsManualChanges() {
        assertEquals(0, MediaLevel.target(MediaLevel.parse("выключи звук"), 0, 15, 7, -1));
        int restore = MediaLevel.parse("верни звук");
        assertEquals(7, MediaLevel.target(restore, 0, 15, 0, 7));
        assertEquals(-1, MediaLevel.target(restore, 0, 15, 4, 7));
        assertEquals(-1, MediaLevel.target(restore, 0, 15, 0, -1));
        assertEquals(-1, MediaLevel.target(restore, 0, 15, 0, 20));
    }

    @Test public void scalesToStreamRange() {
        assertEquals(6, MediaLevel.target(40, 0, 15, 7, -1));
        assertEquals(1, MediaLevel.target(1, 0, 15, 7, -1));
        assertEquals(8, MediaLevel.target(50, 1, 15, 7, -1));
    }

    @Test public void clockUsesLocalTimeAndRussianMonth() {
        LocalDateTime time = LocalDateTime.of(2024, 2, 29, 7, 5);
        assertEquals("07:05", ScreenModule.clock("который час", time));
        assertEquals("четверг, 29 февраля 2024", ScreenModule.clock("какое сегодня число", time));
        assertNull(ScreenModule.clock("домой", time));
        assertNull(ScreenModule.clock("открой карплей", time));
    }

    @Test public void namesCannotShadowProjectionOrContainChains() {
        assertTrue(ShortcutsModule.validName("Мой плеер"));
        for (String name : new String[]{"CarPlay", "кар плей", "андроид авто", "рабочий стол",
                "домашний экран", "радио и домой", "потом", "!"}) assertFalse(name, ShortcutsModule.validName(name));
    }
}
