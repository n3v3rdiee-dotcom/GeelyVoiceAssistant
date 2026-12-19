package com.geely.voiceassistant;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public class VoiceRuntimeTest {
    @Before
    public void resetRuntime() {
        VoiceRuntime.reset();
    }

    @Test
    public void acceptedStartIsNotRecording() {
        VoiceRuntime.noteStartAccepted();
        VoiceRuntime.Snapshot snapshot = VoiceRuntime.snapshot();
        Assert.assertTrue(snapshot.startAccepted);
        Assert.assertFalse(snapshot.recording);
        Assert.assertEquals(
                "Запрос запуска принят, запись ещё не подтверждена",
                snapshot.screenLine(true, "привет джилли"));
    }

    @Test
    public void recordingShowsWakeOnlyAfterTheMicIsOpen() {
        VoiceRuntime.noteForeground();
        VoiceRuntime.noteRecording(true);
        VoiceRuntime.noteEngine(true, "sherpa-onnx готов");
        Assert.assertEquals(
                "Микрофон пишет. Ожидание фразы «привет джилли»",
                VoiceRuntime.snapshot().screenLine(true, "привет джилли"));
        VoiceRuntime.noteStopped();
        Assert.assertEquals("Служба микрофона остановлена", VoiceRuntime.snapshot().screenLine(true, "привет джилли"));
    }
}
