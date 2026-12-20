package com.geely.voiceassistant.voice;

import org.junit.Test;
import static org.junit.Assert.*;

public class CaptureReadTest implements CaptureRead.Clock {
    long ms;
    public long now() { return ms; }
    public void pause(long delay) { assertTrue(delay > 0); ms += delay; }

    @Test public void stalledInputYieldsToWatchdogAndRecovers() throws Exception {
        MicWatchdog watchdog = new MicWatchdog();
        short[] frame = new short[1600];
        for (int cycle = 0; cycle < 100; cycle++) {
            long start = ms;
            while (true) {
                int read = CaptureRead.frame(frame, (b, off, len) -> 0, this);
                assertEquals(0, read);
                assertTrue(ms - start <= 2200);
                if (watchdog.observe(ms, read, 0, true) == MicWatchdog.Reason.EMPTY_READS) break;
            }
            assertEquals(1600, CaptureRead.frame(frame, (b, off, len) -> len, this));
            watchdog.observe(ms, 1600, 1, true);
        }
    }

    @Test public void queuedSpeechStopsAtFirstShortReadWithoutWaitingForNextCommand() {
        int[] reads = {1600, 320, 1600};
        int[] index = {0};
        int n = CaptureRead.discardQueued((b, off, len) -> reads[index[0]++], new short[1600], 8000);
        assertEquals(1920, n);
        assertEquals(2, index[0]);
    }

    @Test public void speechDrainIsBoundedAndPropagatesRecorderErrors() {
        short[] frame = new short[1600];
        assertEquals(0, CaptureRead.discardQueued((b, off, len) -> 0, frame, 8000));
        assertEquals(8010, CaptureRead.discardQueued((b, off, len) -> len, frame, 8010));
        assertEquals(-6, CaptureRead.discardQueued((b, off, len) -> -6, frame, 8000));
        assertEquals(16 * frame.length, CaptureRead.discardQueued((b, off, len) -> len, frame, Integer.MAX_VALUE));
    }

    @Test public void partialFramesPreserveOffsetAndErrors() throws Exception {
        short[] frame = new short[1600];
        assertEquals(1600, CaptureRead.frame(frame, (b, off, len) -> {
            assertEquals(1600 - off, len);
            return Math.min(800, len);
        }, this));
        assertEquals(50, ms);
        assertEquals(-6, CaptureRead.frame(frame, (b, off, len) -> off == 0 ? 200 : -6, this));
        assertEquals(300, CaptureRead.frame(frame, (b, off, len) -> off == 0 ? 300 : 0, this));
    }
}
