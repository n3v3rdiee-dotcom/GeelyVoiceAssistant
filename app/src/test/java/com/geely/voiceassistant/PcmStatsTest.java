package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.PcmRing;
import com.geely.voiceassistant.voice.PcmStats;
import org.junit.Assert;
import org.junit.Test;

public class PcmStatsTest {
    @Test
    public void countsClipAndMean() {
        PcmStats stats = PcmStats.of(new short[] {32767, -32768, 0, 10}, 4);
        Assert.assertEquals(-32768, stats.min);
        Assert.assertEquals(32767, stats.max);
        Assert.assertEquals(2, stats.clipped);
        Assert.assertEquals(2, stats.zeroCross);
    }

    @Test
    public void ringKeepsTheNewestSamples() {
        PcmRing ring = new PcmRing(4);
        ring.add(new short[] {1, 2, 3}, 3);
        ring.add(new short[] {4, 5, 6}, 3);
        Assert.assertArrayEquals(new short[] {3, 4, 5, 6}, ring.copy());
        ring.clear();
        Assert.assertEquals(0, ring.copy().length);
        ring.add(new short[] {8, 9}, 2);
        Assert.assertArrayEquals(new short[] {8, 9}, ring.copy());
    }
}
