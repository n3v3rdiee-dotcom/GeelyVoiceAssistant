package com.geely.voiceassistant;

import org.junit.Test;
import static org.junit.Assert.*;

public class ExternalListenTest {
    @Test public void concurrentDuplicateEventsDoNotCancelTheFirstPress() {
        ExternalListen gate = new ExternalListen();
        assertEquals(1, java.util.stream.IntStream.range(0, 100).parallel()
                .filter(i -> gate.accept(1000)).count());
        assertFalse(gate.accept(1199));
        assertTrue(gate.accept(1200));
    }
}
