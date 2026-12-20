package com.geely.voiceassistant;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public class AssistantStateTest {
    @Test public void widgetRefreshTracksStatusChangesOnly() {
        AssistantState.noteForeground();
        AssistantState.noteRecording(true);
        AssistantState.Snapshot first = AssistantState.snapshot();
        Assert.assertFalse(first.sameWidgetStatus(null));
        AssistantState.noteRecording(true);
        Assert.assertTrue(first.sameWidgetStatus(AssistantState.snapshot()));
        AssistantState.noteListening(true);
        Assert.assertFalse(first.sameWidgetStatus(AssistantState.snapshot()));
        AssistantState.noteListening(false);
        AssistantState.noteMicFailure("Микрофон недоступен");
        Assert.assertFalse(first.sameWidgetStatus(AssistantState.snapshot()));
    }

    @Test public void unchangedAudioFramesReuseStatus() {
        AssistantState.noteForeground();
        AssistantState.noteWorker(true);
        AssistantState.noteEngine(true, "готов");
        AssistantState.noteRecording(true);
        var first = AssistantState.snapshot();
        for (int i = 0; i < 600; i++) {
            AssistantState.noteRecording(true);
            Assert.assertSame(first, AssistantState.snapshot());
        }
        AssistantState.noteRecording(false);
        Assert.assertNotSame(first, AssistantState.snapshot());
        AssistantState.noteRecording(true);
        Assert.assertTrue(AssistantState.snapshot().error.isEmpty());
    }

    @Test public void snapshotDoesNotChangeWhenNewWorkerStarts() {
        AssistantState.noteForeground();
        var before = AssistantState.snapshot();
        String screen = before.screenLine(true, "джилли");
        String widget = before.widgetLine(true, "джилли");
        AssistantState.noteWorker(true);
        Assert.assertEquals(screen, before.screenLine(true, "джилли"));
        Assert.assertEquals(widget, before.widgetLine(true, "джилли"));
        Assert.assertFalse(before.sameWidgetStatus(AssistantState.snapshot()));
    }

    @Test public void restartedServiceDoesNotKeepStoppedError() {
        AssistantState.noteStopped();
        AssistantState.noteCreated();
        AssistantState.noteForeground();
        AssistantState.noteWorker(true);
        AssistantState.noteEngine(true, "готов");
        AssistantState.noteRecording(true);
        Assert.assertTrue(AssistantState.snapshot().error.isEmpty());
    }

    @Before
    public void resetState() {
        AssistantState.reset();
    }

    @Test
    public void acceptedStartIsNotRecording() {
        AssistantState.noteStartAccepted();
        AssistantState.Snapshot snapshot = AssistantState.snapshot();
        Assert.assertTrue(snapshot.startAccepted);
        Assert.assertFalse(snapshot.recording);
        Assert.assertEquals(
                "Запрос запуска принят, запись ещё не подтверждена",
                snapshot.screenLine(true, "привет джилли"));
    }

    @Test
    public void errorReasonIsSharedByScreenAndWidget() {
        AssistantState.noteForeground();
        AssistantState.noteRecording(false);
        AssistantState.Snapshot snapshot = AssistantState.snapshot();
        Assert.assertEquals("Служба на переднем плане, микрофон не пишет", snapshot.error);
        Assert.assertEquals(snapshot.error, snapshot.screenLine(true, "привет джилли"));
        Assert.assertEquals(snapshot.error, snapshot.widgetLine(true, "привет джилли"));
    }

    @Test
    public void recordingShowsWakeOnlyAfterTheMicIsOpen() {
        AssistantState.noteForeground();
        AssistantState.noteRecording(true);
        AssistantState.noteEngine(true, "sherpa-onnx готов");
        Assert.assertEquals(
                "Микрофон пишет. Ожидание фразы «привет джилли»",
                AssistantState.snapshot().screenLine(true, "привет джилли"));
        Assert.assertEquals(
                "Скажите «привет джилли»",
                AssistantState.snapshot().widgetLine(true, "привет джилли"));
        AssistantState.noteStopped();
        Assert.assertEquals("Служба микрофона остановлена", AssistantState.snapshot().screenLine(true, "привет джилли"));
    }

    @Test
    public void deadWorkerDoesNotShowWakeWaiting() {
        AssistantState.noteForeground();
        AssistantState.noteWorker(true);
        AssistantState.noteRecording(true);
        AssistantState.noteEngine(true, "sherpa-onnx готов");
        AssistantState.noteWorker(false);
        AssistantState.Snapshot snapshot = AssistantState.snapshot();
        Assert.assertEquals("Рабочий поток голоса остановился", snapshot.screenLine(true, "привет джилли"));
        Assert.assertFalse(snapshot.screenLine(true, "привет джилли").contains("Ожидание фразы"));
        Assert.assertEquals("Рабочий поток голоса остановился", snapshot.widgetLine(true, "привет джилли"));
    }

    @Test
    public void micFailureKeepsTheRealReason() {
        AssistantState.noteForeground();
        AssistantState.noteMicFailure("Микрофон оборвался");
        Assert.assertEquals("Микрофон оборвался", AssistantState.snapshot().screenLine(true, "привет джилли"));
        Assert.assertFalse(AssistantState.snapshot().recording);
    }
}
