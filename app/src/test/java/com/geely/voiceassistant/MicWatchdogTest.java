package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.PcmStats;
import com.geely.voiceassistant.voice.MicWatchdog;
import com.geely.voiceassistant.voice.MicWatchdog.Reason;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class MicWatchdogTest {
    private final MicWatchdog monitor = new MicWatchdog();
    private long now;

    private Reason read(int count, int peak, boolean idle) {
        Reason decision = monitor.observe(now, count, peak, idle);
        now += 100;
        return decision;
    }

    private void zeros(int blocks) {
        for (int i = 0; i < blocks; i++) assertEquals(Reason.NONE, read(1600, 0, true));
    }

    @Test public void reopensAfterContinuousZeroPcmWithBoundedBackoff() {
        for (int seconds : new int[]{30, 60, 120, 120}) {
            zeros(seconds * 10);
            assertEquals(Reason.ZERO_PCM, read(1600, 0, true));
        }
    }

    @Test public void quietSamplesWithZeroRmsCountAsRealSignal() {
        PcmStats level = PcmStats.of(new short[]{0, 0, -1, 0, 0, 0, 0, 0}, 8);
        assertEquals(0, level.rms);
        zeros(300);
        assertEquals(Reason.NONE, read(8, level.peak, true));
        zeros(300);
        assertEquals(Reason.ZERO_PCM, read(1600, 0, true));
        assertEquals(Reason.NONE, read(8, level.peak, true));
        zeros(300);
        assertEquals(Reason.ZERO_PCM, read(1600, 0, true));
    }

    @Test public void pausesAndCommandsCannotTriggerOrAccumulateRecovery() {
        zeros(300);
        for (int i = 0; i < 1800; i++) assertEquals(Reason.NONE, read(1600, 0, false));
        zeros(300);
        assertEquals(Reason.ZERO_PCM, read(1600, 0, true));
    }

    @Test public void suspendTimeAndSlowPartialReadsAreNotSamples() {
        zeros(100);
        now += 180_000;
        zeros(230);
        monitor.reset();
        for (int i = 0; i < 500; i++) assertEquals(Reason.NONE, read(20, 0, true));
    }

    @Test public void noDataIsSeparateFromZeroPcmAndReadFailures() {
        zeros(299);
        for (int i = 0; i < 20; i++) assertEquals(Reason.NONE, read(0, 0, true));
        assertEquals(Reason.EMPTY_READS, read(0, 0, true));
        assertEquals(Reason.NONE, read(-3, 0, true));
        zeros(300);
        assertEquals(Reason.ZERO_PCM, read(1600, 0, true));
    }

    @Test public void intermittentEmptyReadsNeverCountAsASustainedFault() {
        for (int i = 0; i < 1000; i++) {
            assertEquals(Reason.NONE, read(0, 0, true));
            assertEquals(Reason.NONE, read(1600, 0, true));
        }
    }
}
