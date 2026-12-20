package com.geely.voiceassistant.command;

import com.geely.voiceassistant.car.CarCatalog;
import java.util.HashSet;
import org.junit.Test;
import static org.junit.Assert.*;

public class CarWriteTest {
    @Test public void rejectRetractionAcrossChainBoundary() {
        assertTrue(CarCatalog.uncertain("открой багажник и нет не надо"));
        assertTrue(CarCatalog.uncertain("включи кондиционер потом отмени"));
        assertFalse(CarCatalog.uncertain("открой окно и включи кондиционер"));
    }

    @Test public void duplicateAbsoluteWriteIsSkippedOnlyInSameTurn() {
        var seen = new HashSet<String>();
        var open = CarCatalog.match("открой багажник", null);
        assertFalse(CarModule.repeatedWrite(seen, open));
        assertTrue(CarModule.repeatedWrite(seen, open));
        assertFalse(CarModule.repeatedWrite(seen, CarCatalog.match("закрой багажник", null)));
        assertFalse(CarModule.repeatedWrite(new HashSet<>(), open));
    }
}
