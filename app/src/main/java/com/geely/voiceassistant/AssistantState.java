package com.geely.voiceassistant;

import com.geely.voiceassistant.Diagnostics.Event;

/**
 * Single status for the microphone service, the main screen, and the widget.
 * A successful startForegroundService call is only a request.
 */
public final class AssistantState {
    public static final class Snapshot {
        public final boolean startRequested;
        public final boolean startAccepted;
        public final boolean created;
        public final boolean foreground;
        public final boolean recording;
        public final boolean engineReady;
        public final boolean listening;
        public final String detail;
        public final String error;
        public final boolean workerAlive;
        private final boolean workerExpected;

        Snapshot(
                boolean startRequested,
                boolean startAccepted,
                boolean created,
                boolean foreground,
                boolean recording,
                boolean engineReady,
                boolean listening,
                String detail,
                String error,
                boolean workerAlive, boolean workerExpected) {
            this.startRequested = startRequested;
            this.startAccepted = startAccepted;
            this.created = created;
            this.foreground = foreground;
            this.recording = recording;
            this.engineReady = engineReady;
            this.listening = listening;
            this.detail = detail == null ? "" : detail;
            this.error = error == null ? "" : error;
            this.workerAlive = workerAlive;
            this.workerExpected = workerExpected;
        }

        boolean sameWidgetStatus(Snapshot previous) {
            return previous != null && listening == previous.listening && recording == previous.recording
                    && workerAlive == previous.workerAlive && workerExpected == previous.workerExpected
                    && engineReady == previous.engineReady && error.equals(previous.error)
                    && detail.equals(previous.detail);
        }

        public String screenLine(boolean wakeEnabled, String wakePhrase) {
            if (workerExpected && !workerAlive) {
                return error.isEmpty() ? "Рабочий поток голоса остановился" : error;
            }
            if (!error.isEmpty() && (!recording || !engineReady)) {
                return error;
            }
            if (!recording) {
                return detail.isEmpty() ? "Служба микрофона не пишет" : detail;
            }
            if (!engineReady) {
                return error.isEmpty() ? "Микрофон пишет, распознавание ещё не готово" : error;
            }
            if (listening) {
                return "Слушаю";
            }
            if (!wakeEnabled) {
                return "Микрофон пишет. Активация выключена";
            }
            return "Микрофон пишет. Ожидание фразы «" + wakePhrase + "»";
        }

        public String widgetLine(boolean wakeEnabled, String wakePhrase) {
            if (listening) {
                return "Слушаю";
            }
            if (workerExpected && !workerAlive) {
                return error.isEmpty() ? "Рабочий поток голоса остановился" : error;
            }
            if (!error.isEmpty() && (!recording || !engineReady)) {
                return error;
            }
            if (!recording || !engineReady) {
                return detail.isEmpty() ? "Служба микрофона не пишет" : detail;
            }
            if (wakeEnabled) {
                return "Скажите «" + wakePhrase + "»";
            }
            return "Нажмите, чтобы говорить";
        }
    }

    private static boolean startRequested;
    private static boolean startAccepted;
    private static boolean created;
    private static boolean foreground;
    private static boolean recording;
    private static boolean engineReady;
    private static boolean listening;
    private static String detail = "Служба микрофона ещё не запускалась";
    private static String error = "";
    private static boolean workerAlive;
    private static boolean workerExpected;

    private AssistantState() {
    }

    static synchronized void reset() {
        startRequested = false;
        startAccepted = false;
        created = false;
        foreground = false;
        recording = false;
        engineReady = false;
        listening = false;
        detail = "Служба микрофона ещё не запускалась";
        error = "";
        workerAlive = false;
        workerExpected = false;
    }

    public static synchronized void notePermissionMissing() {
        Diagnostics.record(Event.MIC_PERMISSION_MISSING);
        startRequested = false;
        startAccepted = false;
        listening = false;
        error = "Нет разрешения на микрофон";
        detail = error;
    }

    public static synchronized void noteStartAccepted() {
        startRequested = true;
        startAccepted = true;
        if (!created) {
            error = "";
            detail = "Запрос запуска принят, запись ещё не подтверждена";
        }
    }

    public static synchronized void noteStartBlocked(String reason) {
        Diagnostics.record(Event.START_BLOCKED);
        startRequested = true;
        startAccepted = false;
        created = false;
        foreground = false;
        recording = false;
        engineReady = false;
        listening = false;
        error = reason == null || reason.isEmpty() ? "Запуск службы отклонён" : reason;
        detail = error;
    }

    public static synchronized void noteCreated() {
        Diagnostics.record(Event.SERVICE_CREATED);
        error = "";
        created = true;
        detail = "Служба создана, передний план ещё не подтверждён";
    }

    public static synchronized void noteForeground() {
        created = true;
        foreground = true;
        if (!recording) {
            detail = "Служба на переднем плане, микрофон ещё не пишет";
        }
    }

    public static synchronized void noteForegroundBlocked(String reason) {
        Diagnostics.record(Event.FOREGROUND_BLOCKED);
        foreground = false;
        recording = false;
        listening = false;
        error = reason == null || reason.isEmpty() ? "Передний план службы отклонён" : reason;
        detail = error;
    }

    public static synchronized void noteRecording(boolean value) {
        if (recording != value) Diagnostics.record(value ? Event.MIC_STARTED : Event.MIC_STOPPED);
        recording = value;
        if (value) {
            if (error.startsWith("Микрофон") || error.startsWith("Служба на переднем плане")
                    || error.startsWith("Чтение микрофона") || error.startsWith("Ошибка чтения")
                    || error.startsWith("Нет разрешения")) {
                error = "";
            }
            detail = listening ? "Слушаю" : "Микрофон пишет";
        } else if (foreground && error.isEmpty()) {
            error = "Служба на переднем плане, микрофон не пишет";
            detail = error;
        } else if (foreground && !error.isEmpty()) {
            detail = error;
        }
    }

    public static synchronized void noteMicFailure(String reason) {
        recording = false;
        error = reason == null || reason.isEmpty() ? "Микрофон не пишет" : reason;
        detail = error;
    }

    public static synchronized void noteWorker(boolean alive) {
        if (!alive && workerAlive) Diagnostics.record(Event.WORKER_STOPPED);
        workerAlive = alive;
        if (alive) {
            workerExpected = true;
            if ("Рабочий поток голоса остановился".equals(error)) {
                error = "";
            }
            return;
        }
        if (workerExpected) {
            recording = false;
            listening = false;
            error = "Рабочий поток голоса остановился";
            detail = error;
        }
    }

    public static synchronized void noteEngine(boolean ready, String status) {
        Diagnostics.record(ready ? Event.ENGINE_READY : Event.ENGINE_ERROR);
        engineReady = ready;
        if (!ready) {
            error = status == null || status.isEmpty() ? "Распознавание не готово" : status;
            detail = error;
        } else if (recording) {
            error = "";
            detail = listening ? "Слушаю" : "Микрофон пишет";
        }
    }

    public static synchronized void noteListening(boolean value) {
        listening = value;
        if (value) {
            detail = "Слушаю";
        } else if (recording && engineReady) {
            detail = "Микрофон пишет";
        }
    }

    public static synchronized void noteError(String reason) {
        error = reason == null ? "" : reason;
        if (!error.isEmpty()) {
            detail = error;
        }
    }

    public static synchronized void noteStopped() {
        Diagnostics.record(Event.SERVICE_STOPPED);
        created = false;
        foreground = false;
        recording = false;
        engineReady = false;
        listening = false;
        workerAlive = false;
        workerExpected = false;
        error = "Служба микрофона остановлена";
        detail = error;
    }

    public static synchronized boolean listening() {
        return listening;
    }

    private static Snapshot cached;

    public static synchronized Snapshot snapshot() {
        // The audio loop publishes after every frame. Reuse the immutable state until it changes.
        if (cached != null && cached.startRequested == startRequested && cached.startAccepted == startAccepted
                && cached.created == created && cached.foreground == foreground
                && cached.recording == recording && cached.engineReady == engineReady
                && cached.listening == listening && cached.workerAlive == workerAlive
                && cached.workerExpected == workerExpected && cached.detail.equals(detail)
                && cached.error.equals(error)) return cached;
        cached = new Snapshot(
                startRequested,
                startAccepted,
                created,
                foreground,
                recording,
                engineReady,
                listening,
                detail,
                error,
                workerAlive,
                workerExpected);
        return cached;
    }
}
