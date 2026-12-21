package com.geely.voiceassistant;

import com.geely.voiceassistant.speech.SpeechEngine;
import com.geely.voiceassistant.voice.WakeInput;
import java.util.Arrays;
import org.junit.Assert;
import org.junit.Test;

public class WakeInputTest {
    private final WakeInput input = new WakeInput();
    private final Recorder engine = new Recorder();

    @Test public void quietStartIsBoundedAndTrailingSilenceStillReachesDecoder() {
        short[] silence = new short[1600];
        for (int i = 0; i < 600; i++) {
            Assert.assertFalse(input.accept(engine, silence, silence.length));
        }
        Assert.assertNull(engine.last);
        Assert.assertTrue(input.accept(engine, new short[]{4, Short.MIN_VALUE}, 2));
        Assert.assertEquals(24000, engine.last.length);
        Assert.assertEquals(Short.MIN_VALUE, engine.last[23999]);
        Assert.assertTrue(input.accept(engine, silence, silence.length));
        Assert.assertEquals(1600, engine.last.length);
    }

    @Test public void onlyForcedUnmatchedBoundaryCarriesOver() {
        short[] chunk = new short[1600];
        Arrays.fill(chunk, (short) 300);
        for (int i = 0; i < 200; i++) {
            input.accept(engine, chunk, chunk.length);
        }
        input.finish(false);
        input.accept(engine, new short[]{40}, 1);
        Assert.assertEquals(24000, engine.last.length);
        Assert.assertEquals(300, engine.last[0]);
        input.finish(true);
        Assert.assertFalse(input.hasAudio());
        input.accept(engine, new short[]{50}, 1);
        Assert.assertArrayEquals(new short[]{50}, engine.last);
    }

    @Test public void interruptionDiscardsQuietHistory() {
        input.accept(engine, new short[]{2, 3}, 2);
        input.clear();
        input.accept(engine, new short[]{80}, 1);
        Assert.assertArrayEquals(new short[]{80}, engine.last);
    }

    @Test public void measuredPeakMatchesOriginalAtSilenceBoundaryAndAfterCall() {
        WakeInput measured = new WakeInput();
        Recorder other = new Recorder();
        for (int value : new int[]{0, 16, -16, -17, 0, 1, -32768, 32767}) {
            short[] frame = {0, (short) value, 0};
            Assert.assertEquals(input.accept(engine, frame, 3), measured.accept(other, frame, 3, Math.abs(value)));
            Assert.assertArrayEquals(engine.last, other.last);
            if (value == 1) { measured.clear(); input.clear(); }
        }
    }

    private static final class Recorder implements SpeechEngine {
        short[] last;
        public void accept(short[] samples, int count) { last = Arrays.copyOf(samples, count); }
        public String id() { return "test"; }
        public boolean start() { return true; }
        public boolean ready() { return true; }
        public String partial() { return ""; }
        public String finishUtterance() { return ""; }
        public boolean endpoint() { return false; }
        public void resetUtterance() { }
        public void stop() { }
        public String status() { return ""; }
    }
}
