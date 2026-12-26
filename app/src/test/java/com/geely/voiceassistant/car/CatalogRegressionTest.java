package com.geely.voiceassistant.car;

import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogRegressionTest {
    private static CarCatalog.Action match(String text) { return CarCatalog.match(text,null); }

    @Test public void checkEveryPublishedExampleAndItsNegativeControls() {
        Set<String> phrases = new LinkedHashSet<>(CarCatalog.spokenPhrases());
        for (String model : new String[]{"atlas","preface","monjaro","other"})
            for (CarCatalog.Family family : CarCatalog.families(model))
                Collections.addAll(phrases, family.phrases);
        List<String> failures = new ArrayList<>();
        for (String phrase : phrases) {
            if (match(phrase) == null) failures.add(phrase);
            for (String prefix : new String[]{"не ", "как ", "отмена ", "можно ли "})
                assertNull(prefix+phrase, match(prefix+phrase));
            assertNull(phrase, match(phrase + " или нет"));
            assertNull(phrase, match(phrase + " потом отмена"));
        }
        assertTrue(failures.toString(), failures.isEmpty());
        assertTrue(phrases.size() > 100);
        System.out.println("Catalog coverage " + phrases.size());
    }

    @Test public void numericRequestsAreExact() {
        assertEquals(22, match("поставь двадцать два градуса").floatTarget, 0);
        assertEquals(22.5, match("температура двадцать два с половиной").floatTarget, 0);
        assertEquals(2, match("сделай на два градуса теплее").adjust);
        assertEquals(-3, match("на три градуса холоднее").adjust);
        assertEquals(CarIds.FAN_LEVEL_1+2, match("вентилятор на третью скорость").intTarget);
        assertEquals(CarIds.SEAT_HEAT_2, match("подогрев сиденья на второй уровень").intTarget);
        for (String phrase : new String[]{"поставь двадцать два три градуса","температура 28 с половиной",
                "вентилятор 2 3","на пять градусов холоднее","сделай на два три градуса теплее",
                "подогрев левого правого сиденья","подогрев сиденья на четвертый уровень",
                "вентилятор на вторую третью скорость","подогрев сиденья 2 3"})
            assertNull(phrase,match(phrase));
    }

    @Test public void overflowIsRejectedBeforeDispatch() {
        String five = "пауза и плей потом громче затем тише и домой";
        assertEquals(5, PhraseSplit.checked(five).size());
        assertTrue(PhraseSplit.checked(five+" и включи климат").isEmpty());
        assertEquals(Arrays.asList("выключи подогрев руля","выключи подогрев сиденья"),
                PhraseSplit.checked("выключи подогрев руля и сиденья"));
        assertEquals(1, PhraseSplit.checked("обдув на лицо и ноги").size());
    }
}
