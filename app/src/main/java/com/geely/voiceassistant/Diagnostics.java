package com.geely.voiceassistant;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import androidx.core.content.FileProvider;
import com.geely.voiceassistant.store.SettingsStore;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Opt-in app events, separate from both Android logcat and the assistant backup. */
public final class Diagnostics {
    public enum Event {
        LOG_ON, LOG_OFF, LOG_EXPIRED, PROCESS_START, SERVICE_CREATED, SERVICE_STOPPED, START_BLOCKED,
        FOREGROUND_BLOCKED, MIC_PERMISSION_MISSING, MIC_STARTED, MIC_STOPPED, MIC_ERROR, MIC_ZERO_PCM, MIC_EMPTY_READS, MIC_SIGNAL_RETURNED,
        WAKE_PAUSED_CALL, WAKE_PAUSED_RECORDER, WAKE_PAUSED_PASSENGER, WAKE_AVAILABLE, MIC_SILENCED,
        ENGINE_READY, ENGINE_ERROR, WORKER_ERROR, WORKER_STOPPED,
        WAKE_PREVIEW, WAKE_CONFIRMED, WAKE_REJECTED, BUTTON_START, DEBUG_START,
        SESSION_ERROR, SESSION_END, TIMEOUT, CANCELLED, COMMAND_ERROR, NO_MATCH,
        COMMAND_OK, COMMAND_FAILED, MODULE_DISABLED, CAR, PLAYER, NAVIGATION, CALLS,
        BROWSER, YANDEX, SCRIPTS, SHORTCUTS, OTHER_MODULE, CAR_BLOCKED, ECARX_UNAVAILABLE,
        ECARX_WRITE_FAILED, FOCUS_GRANTED, AUDIO_HELD, AUDIO_RELEASED, AUDIO_SOURCE_CHANGED, AUDIO_TIMEOUT, DUCK_RETRY, FOCUS_LOST, FOCUS_GAINED, FOCUS_DELAYED, FOCUS_DENIED, AUDIO_ERROR,
        TTS_READY, TTS_FAILED, TTS_SPOKEN, NOTIFICATION_REPLY
    }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(
            r -> new Thread(r, "gva-diagnostics"));
    private static Application app;
    private static SharedPreferences preferences;
    private static DiagnosticJournal journal;
    private static volatile boolean enabled;
    private static final SessionTrace TRACE = new SessionTrace();
    static synchronized void beginSession() {
        if (enabled()) TRACE.begin(android.os.SystemClock.elapsedRealtime());
    }
    private static boolean writeFailed;
    private static long deadline;
    private static final long HALF_HOUR = 30 * 60_000L;
    private static final Runnable STOP_TIMER = Diagnostics::expireIfDue;
    private static Handler main;

    private Diagnostics() {}

    static void init(Application application) {
        app = application;
        preferences = app.getSharedPreferences("diagnostics", 0);
        journal = new DiagnosticJournal(app.getNoBackupFilesDir(), 256 * 1024);
        main = new Handler(Looper.getMainLooper());
        enabled = preferences.getBoolean("enabled", false);
        deadline = preferences.getLong("deadline", 0);
        expireIfDue();
        record(Event.PROCESS_START);
    }

    static synchronized boolean enabled() {
        if (enabled && expired(deadline, System.currentTimeMillis())) stop(Event.LOG_EXPIRED);
        return enabled;
    }

    static boolean timed() {
        return preferences.getBoolean("timed", false);
    }

    static boolean expired(long end, long now) {
        // Fail closed on a large backwards clock change as well as normal expiry.
        return end != 0 && (end <= now || end - now > HALF_HOUR);
    }

    static synchronized void setTimed(boolean value) {
        preferences.edit().putBoolean("timed", value).apply();
        if (enabled()) schedule();
    }

    static synchronized void setEnabled(boolean value) {
        if (enabled() == value) return;
        if (!value) {
            stop(Event.LOG_OFF);
            return;
        }
        enabled = true;
        schedule();
        record(Event.LOG_ON);
    }

    private static void schedule() {
        deadline = timed() ? System.currentTimeMillis() + HALF_HOUR : 0;
        preferences.edit().putBoolean("enabled", true).putLong("deadline", deadline).apply();
        expireIfDue();
    }

    private static void stop(Event reason) {
        enabled = false;
        deadline = 0;
        main.removeCallbacks(STOP_TIMER);
        preferences.edit().putBoolean("enabled", false).remove("deadline").apply();
        enqueue(reason);
    }

    private static synchronized void expireIfDue() {
        main.removeCallbacks(STOP_TIMER);
        if (enabled() && deadline != 0) {
            main.postDelayed(STOP_TIMER, Math.max(1, deadline - System.currentTimeMillis()));
        }
    }

    static synchronized long stopAt() {
        return deadline;
    }

    static void stats(java.util.function.BiConsumer<Long, Long> ready) {
        IO.execute(() -> {
            long bytes = journal.bytes();
            long last = journal.lastUpdate();
            main.post(() -> ready.accept(bytes, last));
        });
    }

    public static synchronized void record(Event event) {
        if (enabled()) enqueue(event);
    }

    private static void enqueue(Event event) {
        TRACE.add(event, android.os.SystemClock.elapsedRealtime());
        long now = System.currentTimeMillis();
        IO.execute(() -> {
            try {
                journal.append(now, event);
                writeFailed = false;
            } catch (IOException | RuntimeException failure) {
                if (!writeFailed) {
                    writeFailed = true;
                    notifyUser("Не удалось записать журнал. Проверьте свободное место.");
                }
            }
        });
    }

    static synchronized void clear() {
        TRACE.clear();
        IO.execute(() -> {
            try {
                journal.clear();
                deleteSharedReports();
                notifyUser("Журнал очищен");
            } catch (IOException | RuntimeException failure) {
                notifyUser("Не удалось полностью очистить журнал");
            }
        });
    }

    static String filename() {
        return "GeelyVoiceAssistant-" + System.currentTimeMillis() + ".txt";
    }

    static void whenNotEmpty(Runnable ready) {
        IO.execute(() -> {
            if (journal.hasData()) {
                new Handler(Looper.getMainLooper()).post(ready);
            } else {
                notifyUser("Журнал пуст. Включите запись и повторите проблему.");
            }
        });
    }

    static void save(Uri destination) {
        IO.execute(() -> {
            try {
                if (!journal.hasData()) {
                    notifyUser("Журнал пуст");
                    return;
                }
                try (OutputStream out = app.getContentResolver().openOutputStream(destination, "wt")) {
                    if (out == null) throw new IOException();
                    writeReport(out);
                }
                notifyUser("Журнал сохранён");
            } catch (IOException | RuntimeException failure) {
                notifyUser("Не удалось сохранить журнал. Выберите другую папку.");
            }
        });
    }

    static void share(Consumer<Uri> ready) {
        IO.execute(() -> {
            try {
                if (!journal.hasData()) {
                    notifyUser("Журнал пуст");
                    return;
                }
                deleteSharedReports();
                File report = new File(shareDir(), filename());
                try (OutputStream out = new FileOutputStream(report)) {
                    writeReport(out);
                }
                Uri uri = FileProvider.getUriForFile(app, app.getPackageName() + ".diagnostics", report);
                new Handler(Looper.getMainLooper()).post(() -> ready.accept(uri));
            } catch (IOException | RuntimeException failure) {
                notifyUser("Не удалось подготовить журнал");
            }
        });
    }

    private static File shareDir() {
        return new File(app.getCacheDir(), "diagnostic-reports");
    }

    private static void deleteSharedReports() throws IOException {
        File dir = shareDir();
        Files.createDirectories(dir.toPath());
        File[] reports = dir.listFiles();
        if (reports == null) throw new IOException();
        for (File report : reports) Files.deleteIfExists(report.toPath());
    }

    static String details(Context context) {
        SettingsStore settings = new SettingsStore(context);
        AssistantState.Snapshot state = AssistantState.snapshot();
        StringBuilder text = new StringBuilder("Прошивка — ").append(Build.DISPLAY)
                .append("\nАрхитектура — ").append(String.join(", ", Build.SUPPORTED_ABIS))
                .append("\nСлужба — ").append(state.foreground ? "активна" : "в фоне или остановлена")
                .append(" · запись — ").append(state.recording ? "да" : "нет")
                .append(" · распознавание — ").append(state.engineReady ? "готово" : "не готово")
                .append(" · голосовой поток — ").append(state.workerAlive ? "работает" : "остановлен")
                .append(" · ошибка — ").append(state.error.isEmpty() ? "нет" : "есть")
                .append("\nАктивные модули");
        for (String id : SettingsStore.MODULE_IDS) if (settings.moduleEnabled(id)) text.append(" ").append(id);
        Usage usage = new Usage(context);
        if (usage.enabled("measure")) text.append("\n").append(usage.summary());
        return text.toString();
    }

    private static void writeReport(OutputStream out) throws IOException {
        SettingsStore settings = new SettingsStore(app);
        AssistantState.Snapshot state = AssistantState.snapshot();
        String header = "GeelyVoiceAssistant " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE
                + ") " + BuildConfig.BUILD_TYPE + " / Android API " + Build.VERSION.SDK_INT
                + "\nExported UTC " + Instant.now() + "\nState at export: car=" + settings.carModel()
                + " assistant=" + settings.assistantEnabled() + " wake=" + settings.wakeEnabled()
                + " mic=" + state.recording + " engine=" + state.engineReady
                + " tts=" + settings.ttsEnabled() + " channel=" + settings.audioChannel()
                + " audio=" + settings.otherAudioMode() + " experimentalDuck=" + settings.experimentalDuck() + "\n";
        StringBuilder access = new StringBuilder("Access at export:");
        for (AppAccess item : AppAccess.values()) {
            access.append(' ').append(item.name()).append('=').append(item.status(app));
        }
        header += access + "\n" + details(app) + "\n" + SystemHealth.exportAudio(app)
                + "\n" + SystemHealth.wakeReport + TRACE.report() + "\n\nEvents (UTC)\n";
        out.write(header.getBytes(StandardCharsets.UTF_8));
        journal.copyTo(out);
    }

    private static void notifyUser(String text) {
        new Handler(Looper.getMainLooper()).post(() ->
                android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show());
    }
}
