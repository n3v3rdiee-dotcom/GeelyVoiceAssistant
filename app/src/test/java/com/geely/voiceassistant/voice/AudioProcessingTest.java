package com.geely.voiceassistant.voice;

import static org.junit.Assert.*;
import java.util.ArrayDeque;
import java.util.Random;
import org.junit.Test;

public class AudioProcessingTest {
    @Test public void levelsMatchIndependentReference() {
        Random random = new Random(702);
        short[] samples = new short[1600];
        for (int pass = 0; pass < 300; pass++) {
            for (int i = 0; i < samples.length; i++) samples[i] = (short) random.nextInt();
            int count = random.nextInt(1800);
            MicLevel old = MicLevel.of(samples, count);
            PcmStats stats = PcmStats.of(samples, count);
            assertEquals(old.rms, stats.rms);
            assertEquals(old.peak, stats.peak);
            assertEquals(old.zero, stats.zero);
        }
        assertEquals(32768, PcmStats.of(new short[]{Short.MIN_VALUE}, 1).peak);
        assertTrue(PcmStats.of(new short[0], 10).zero);
        assertTrue(PcmStats.of(null, 1).zero);
    }

    @Test public void ringMatchesQueueAcrossWrapsAndLongReads() {
        Random random = new Random(703);
        for (int capacity : new int[]{1, 3, 16, 31, 24000}) {
            PcmRing ring = new PcmRing(capacity);
            ArrayDeque<Short> queue = new ArrayDeque<>();
            for (int pass = 0; pass < 80; pass++) {
                if (pass % 29 == 0) {
                    ring.clear();
                    queue.clear();
                }
                short[] input = new short[capacity > 100 ? 1600 : random.nextInt(55)];
                int count = random.nextInt(input.length + 4) - 1;
                for (int i = 0; i < input.length; i++) {
                    input[i] = (short) random.nextInt();
                    if (i < count) {
                        if (queue.size() == capacity) queue.remove();
                        queue.add(input[i]);
                    }
                }
                ring.add(input, count);
                short[] actual = ring.copy();
                assertEquals(queue.size(), actual.length);
                int i = 0;
                for (short value : queue) assertEquals(value, actual[i++]);
            }
        }
    }

    @Test public void repeatedPartialStillNeedsConfirmationAndHonorsWakeChanges() {
        WakeInput input = new WakeInput();
        String phrase = "привет джили включи климат";
        String wake = "привет джилли";
        WakeTurn first = input.match(phrase, wake);
        assertEquals(WakeTurn.Decision.PREVIEW, first.decide(false, false));
        assertSame(first, input.match(new String(phrase), wake));
        assertEquals(WakeTurn.Decision.COMMAND, input.match(phrase, wake).decide(true, true));
        assertEquals(WakeTurn.Decision.CANCEL, input.match(phrase, "ок машина").decide(true, true));
        assertFalse(input.match("", wake).matched);
        assertFalse(input.match(phrase, "").matched);
        WakeTurn next = input.match(phrase, wake);
        input.finish(true);
        assertNotSame(next, input.match(phrase, wake));
    }
}
