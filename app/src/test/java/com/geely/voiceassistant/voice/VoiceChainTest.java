package com.geely.voiceassistant.voice;

import org.junit.Test;
import static org.junit.Assert.*;

public class VoiceChainTest {
    @Test public void stoppedWorkerCannotReportOldAudioOrRecognition() {
        VoiceChain.noteWorker(true);
        VoiceChain.noteModel(true, "ready");
        VoiceChain.noteMic(true, 3, 3, 123, 300, "", PcmStats.of(new short[]{-9, 0, 300}, 3));
        VoiceChain.noteDecode("partial", true);
        VoiceChain.noteFinal("final");
        VoiceChain.noteWake(true);
        VoiceChain.noteWorker(false);
        var status = VoiceChain.snapshot();
        assertFalse(status.modelLoaded);
        assertFalse(status.micOpen);
        assertFalse(status.wakeMatch);
        assertFalse(status.fedToEngine);
        assertFalse(status.endpointSeen);
        assertFalse(status.finalSeen);
        assertEquals(0, status.decodeBuffers);
        assertEquals(0, status.sampleMax);
        assertEquals(0, VoiceChain.currentRms());
        assertEquals("", status.lastFinal);
        assertEquals("", status.engineStatus);
    }

    @Test public void failedCaptureDoesNotReusePreviousMeasurements() {
        VoiceChain.noteMic(true, 2, 3, 100, 123, "", PcmStats.of(new short[]{-100, 123}, 2));
        VoiceChain.noteMic(false, -6, 1, 100, 123, "обрыв", PcmStats.of(new short[]{-100, 123}, 2));
        var status = VoiceChain.snapshot();
        assertEquals(0, status.rms);
        assertEquals(0, status.peak);
        assertEquals(0, status.sampleMin);
        assertEquals(-6, status.lastRead);
        assertEquals("обрыв", status.micFailure);
    }
}
