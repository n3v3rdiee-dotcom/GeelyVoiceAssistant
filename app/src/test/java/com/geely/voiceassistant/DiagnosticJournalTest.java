package com.geely.voiceassistant;

import com.geely.voiceassistant.Diagnostics.Event;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class DiagnosticJournalTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private String read(DiagnosticJournal journal) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        journal.copyTo(out);
        return out.toString(StandardCharsets.UTF_8.name());
    }

    @Test public void persistsAcrossRestartAndUsesUtc() throws IOException {
        DiagnosticJournal journal = new DiagnosticJournal(folder.getRoot(), 1024);
        assertFalse(journal.hasData());
        assertEquals(0, journal.bytes());
        assertEquals(0, journal.lastUpdate());
        journal.append(0, Event.LOG_ON);
        assertTrue(journal.lastUpdate() > 0);
        journal.append(123, Event.MIC_STARTED);
        assertEquals("1970-01-01T00:00:00Z LOG_ON\n1970-01-01T00:00:00.123Z MIC_STARTED\n",
                read(new DiagnosticJournal(folder.getRoot(), 1024)));
    }

    @Test public void rotationKeepsNewestCompleteEntriesInOrder() throws IOException {
        DiagnosticJournal journal = new DiagnosticJournal(folder.getRoot(), 48);
        journal.append(0, Event.LOG_ON);
        journal.append(1, Event.ENGINE_READY);
        journal.append(2, Event.LOG_OFF);
        String text = read(journal);
        assertFalse(text.contains("LOG_ON"));
        assertTrue(text.contains("ENGINE_READY\n"));
        assertTrue(text.endsWith("LOG_OFF\n"));
        assertTrue(text.length() <= 96);
        assertEquals(text.length(), journal.bytes());
    }

    @Test public void clearRemovesBothGenerationsAndAllowsRestart() throws IOException {
        DiagnosticJournal journal = new DiagnosticJournal(folder.getRoot(), 48);
        journal.append(0, Event.LOG_ON);
        journal.append(1, Event.LOG_OFF);
        journal.clear();
        journal.clear();
        assertFalse(journal.hasData());
        assertEquals("", read(journal));
        journal.append(2, Event.ENGINE_ERROR);
        assertTrue(journal.hasData());
        assertFalse(read(journal).contains("LOG_ON"));
    }

    @Test public void everyEventHasOnlyAStructuredCode() throws IOException {
        DiagnosticJournal journal = new DiagnosticJournal(folder.getRoot(), 65536);
        for (Event event : Event.values()) journal.append(0, event);
        String[] lines = read(journal).split("\n");
        assertEquals(Event.values().length, lines.length);
        for (String line : lines) assertTrue(line.matches("1970-01-01T00:00:00Z [A-Z_]+"));
    }
}
