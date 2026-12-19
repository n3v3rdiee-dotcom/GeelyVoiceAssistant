package com.geely.voiceassistant.car;

import com.geely.voiceassistant.voice.PhraseSplit;
import org.junit.Test;
import static org.junit.Assert.*;

public class CommandSafetyTest {
    private static CarCatalog.Action match(String text) {
        return CarCatalog.match(text, null);
    }

    @Test public void preservePolarity() {
        for (String item : new String[]{"подогрев лобового", "подогрев руля", "подогрев зеркал",
                "сервис дворников", "кондиционер", "климат", "обдув", "ближний свет", "разморозку"}) {
            assertTrue(item, match("включи " + item).intTarget != 0);
            assertEquals(item, 0, match("выключи " + item).intTarget);
        }
        assertEquals(0, match("выключи вентилятор").intTarget);
        assertNull(match("включи все подогревы"));
        assertEquals(0, match("выключи все подогревы").intTarget);
        assertEquals(0, match("выключи разморозку").then[0].intTarget);
    }

    @Test public void rejectAmbiguousActions() {
        for (String text : new String[]{"багажник закрыт?", "позвони люке", "не открывай люк",
                "не открой багажник", "открой и закрой окно", "открой зимний плейлист",
                "выключи режим проветривания", "выключи зимний режим", "крышка",
                "открой окно на немного", "открой окно на 101", "открой окно на 2 5",
                "расскажи про снег", "позвони дворнику", "открой окно багажника",
                "выключи и включи свет", "кондиционер", "позвони рулю", "расскажи про подогрев руля",
                "включи дворники", "выключи автоматический свет", "закрой машину", "не включай кондиционер"}) {
            assertNull(text, match(text));
        }
    }

    @Test public void exactNumbers() {
        assertEquals(50f, match("открой окно на пятьдесят процентов").floatTarget, 0f);
        assertEquals(35f, match("открой правое окно на тридцать пять").floatTarget, 0f);
        assertNull(match("температура двадцать девять"));
        assertNull(match("температура 9999999999999"));
        assertNull(match("температура 22 5"));
        assertEquals(28f, match("климат двадцать восемь").floatTarget, 0f);
    }

    @Test public void windowsAreIndependentOfRoof() {
        CarCatalog.Action windows = match("закрой все окна");
        assertEquals(3, windows.then.length);
        assertFalse(CarCatalog.unavailableOnModel(windows, "preface"));
        assertEquals(5, match("закрой все").then.length);
    }

    @Test public void separateCommandsExceptAirDirections() {
        assertEquals(2, PhraseSplit.split("включи кондиционер и останови музыку").size());
        assertEquals(2, PhraseSplit.split("обдув на лицо и ноги и пауза").size());
        assertEquals(CarIds.BLOWING_FACE_LEG, match(PhraseSplit.split("обдув на лицо и ноги").get(0)).intTarget);
    }

    @Test public void preparationsRequireTheirOwnPermissionAndFeature() {
        for (String name : new String[]{"зимний режим", "летний режим", "проветри салон"}) {
            assertTrue(match(name).preparation);
        }
        assertEquals("temp", match("зимний режим").family);
        assertFalse(match("температура 24").preparation);
    }

    @Test public void monjaroRestoresColorWithoutWritingBlackForOn() {
        assertEquals(0xffffff, CarAdapter.rememberedColor(null, 0));
        assertEquals(0x123456, CarAdapter.rememberedColor(0, 0x123456));
        assertEquals(0xabcdef, CarAdapter.rememberedColor(0xabcdef, 0x123456));
    }

    @Test public void catalogExamplesAreHandled() {
        for (String phrase : CarCatalog.spokenPhrases()) assertNotNull(phrase, match(phrase));
        assertEquals(CarIds.CIRCULATION_OUTSIDE, match("свежий воздух").intTarget);
        assertEquals(CarIds.DRIVE_SPORT_PLUS, match("режим спорт плюс").intTarget);
    }
}
