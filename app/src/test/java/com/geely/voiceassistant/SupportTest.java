package com.geely.voiceassistant;

import com.geely.voiceassistant.car.CarCatalog;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import org.junit.Test;
import static org.junit.Assert.*;

public class SupportTest {
    @Test public void searchNormalizesAndDeduplicatesWithoutRunningExamples() {
        CommandGuide guide = new CommandGuide();
        guide.add("Стёкла", "Подогрев заднего стекла");
        guide.add("Стёкла", "Подогрев заднего стекла");
        guide.add("Стёкла", "Обдув лобового");
        guide.add("Музыка", "Следующий трек");
        assertEquals(2, guide.search("  СТЕКЛА ").get("Стёкла").size());
        assertEquals(1, guide.search("ОБДУВ!").get("Стёкла").size());
        assertEquals(2, guide.search("").size());
        assertTrue(guide.search("неизвестно").isEmpty());
    }

    private boolean allowed(String phrase, String model, String... disabled) {
        return CommandGuide.allowed(CarCatalog.match(phrase, null), model, new HashSet<>(Arrays.asList(disabled)));
    }

    @Test public void guideRespectsCarCapabilities() {
        assertFalse(allowed("открой люк", "preface"));
        assertTrue(allowed("открой люк", "atlas"));
        assertTrue(allowed("закрой все окна", "preface"));
        assertFalse(allowed("закрой все", "preface"));
        assertFalse(allowed("включи ближний свет", "atlas"));
        assertTrue(allowed("включи ближний свет", "preface"));
        assertFalse(allowed("яркость максимум", "monjaro"));
        assertFalse(allowed("не открывай люк", "atlas"));
    }

    @Test public void disabledStepsHideTheWholeExample() {
        assertTrue(allowed("зимний режим", "atlas"));
        for (String id : new String[]{"prepare", "seats", "temp"}) {
            assertFalse(id, allowed("зимний режим", "atlas", id));
        }
        assertFalse(allowed("проветри салон", "atlas", "fan"));
        assertTrue(allowed("температура 22", "atlas", "prepare"));
    }

    @Test public void warningsRespectUserChoices() {
        assertTrue(SystemHealth.relevant(false, true, true, true).isEmpty());
        assertEquals(Arrays.asList(AppAccess.MIC, AppAccess.NOTIFICATIONS),
                SystemHealth.relevant(true, false, false, false));
        assertTrue(SystemHealth.relevant(true, true, false, false).contains(AppAccess.CONTACTS));
        assertTrue(SystemHealth.relevant(true, false, true, false).contains(AppAccess.MEDIA));
        assertTrue(SystemHealth.relevant(true, false, false, true).contains(AppAccess.MEDIA));
        assertEquals(1, Collections.frequency(SystemHealth.relevant(true, true, true, true), AppAccess.MEDIA));
    }

    @Test public void readinessRequiresRunningWorkerAndRecording() {
        AssistantState.reset();
        try {
            AssistantState.noteForeground();
            AssistantState.noteEngine(true, "ready");
            assertFalse(SystemHealth.ready(true, AssistantState.snapshot()));
            AssistantState.noteRecording(true);
            assertFalse(SystemHealth.ready(true, AssistantState.snapshot()));
            AssistantState.noteWorker(true);
            assertTrue(SystemHealth.ready(true, AssistantState.snapshot()));
            assertFalse(SystemHealth.ready(false, AssistantState.snapshot()));
            AssistantState.noteMicFailure("error");
            assertFalse(SystemHealth.ready(true, AssistantState.snapshot()));
        } finally {
            AssistantState.reset();
        }
    }

    @Test public void recordingLimitSurvivesRestartAndClockChanges() {
        long start = 100000000L;
        long end = start + 1800000;
        assertFalse(Diagnostics.expired(0, end));
        assertFalse(Diagnostics.expired(end, start));
        assertFalse(Diagnostics.expired(end, end - 1));
        assertTrue(Diagnostics.expired(end, end));
        assertTrue(Diagnostics.expired(end, end + 1));
        assertTrue(Diagnostics.expired(end, start - 1));
    }
}
