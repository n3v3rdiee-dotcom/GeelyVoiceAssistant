package com.geely.voiceassistant;

/**
 * Real microphone-service state. A successful startForegroundService call is only a request.
 * The head-unit boot restriction is not proven by this snapshot.
 */
public final class VoiceRuntime {
    public static final class Snapshot {
        public final boolean startRequested;
        public final boolean startAccepted;
        public final boolean created;
        public final boolean foreground;
        public final boolean recording;
        public final boolean engineReady;
        public final String detail;

        Snapshot(
                boolean startRequested,
                boolean startAccepted,
                boolean created,
                boolean foreground,
                boolean recording,
                boolean engineReady,
                String detail) {
            this.startRequested = startRequested;
            this.startAccepted = startAccepted;
            this.created = created;
            this.foreground = foreground;
            this.recording = recording;
            this.engineReady = engineReady;
            this.detail = detail == null ? "" : detail;
        }

        public String screenLine(boolean wakeEnabled, String wakePhrase) {
            if (!recording) {
                return detail.isEmpty() ? "Служба микрофона не пишет" : detail;
            }
            if (!engineReady) {
                return "Микрофон пишет, распознавание ещё не готово";
            }
            if (!wakeEnabled) {
                return "Микрофон пишет. Активация выключена";
            }
            return "Микрофон пишет. Ожидание фразы «" + wakePhrase + "»";
        }
    }

    private static boolean startRequested;
    private static boolean startAccepted;
    private static boolean created;
    private static boolean foreground;
    private static boolean recording;
    private static boolean engineReady;
    private static String detail = "Служба микрофона ещё не запускалась";

    private VoiceRuntime() {
    }

    static synchronized void reset() {
        startRequested = false;
        startAccepted = false;
        created = false;
        foreground = false;
        recording = false;
        engineReady = false;
        detail = "Служба микрофона ещё не запускалась";
    }

    public static synchronized void notePermissionMissing() {
        startRequested = false;
        startAccepted = false;
        detail = "Нет разрешения на микрофон";
    }

    public static synchronized void noteStartAccepted() {
        startRequested = true;
        startAccepted = true;
        if (!created) {
            detail = "Запрос запуска принят, запись ещё не подтверждена";
        }
    }

    public static synchronized void noteStartBlocked(String reason) {
        startRequested = true;
        startAccepted = false;
        created = false;
        foreground = false;
        recording = false;
        engineReady = false;
        detail = reason == null || reason.isEmpty() ? "Запуск службы отклонён" : reason;
    }

    public static synchronized void noteCreated() {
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
        foreground = false;
        recording = false;
        detail = reason == null || reason.isEmpty() ? "Передний план службы отклонён" : reason;
    }

    public static synchronized void noteRecording(boolean value) {
        recording = value;
        if (value) {
            detail = "Микрофон пишет";
        } else if (foreground) {
            detail = "Служба на переднем плане, микрофон не пишет";
        }
    }

    public static synchronized void noteEngine(boolean ready, String status) {
        engineReady = ready;
        if (!ready && status != null && !status.isEmpty()) {
            detail = status;
        }
    }

    public static synchronized void noteStopped() {
        created = false;
        foreground = false;
        recording = false;
        engineReady = false;
        detail = "Служба микрофона остановлена";
    }

    public static synchronized Snapshot snapshot() {
        return new Snapshot(startRequested, startAccepted, created, foreground, recording, engineReady, detail);
    }
}
