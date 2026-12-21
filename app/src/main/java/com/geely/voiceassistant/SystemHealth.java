package com.geely.voiceassistant;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.store.SettingsStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class SystemHealth {
    private static final ExecutorService CHECKS = Executors.newSingleThreadExecutor();
    private static final ExecutorService AUDIO = Executors.newSingleThreadExecutor();
    static volatile CarAdapter activeCar;
    static volatile com.geely.voiceassistant.voice.SessionAudio activeAudio;
    static volatile String wakeReport = "После включения экрана проверок ещё не было";

    static void afterWake(Context context) {
        Context app = context.getApplicationContext();
        checkCar(app, car -> {
            AssistantState.Snapshot state = AssistantState.snapshot();
            wakeReport = "После включения экрана · " + java.text.DateFormat.getDateTimeInstance().format(new java.util.Date())
                    + "\nМикрофон — " + (state.recording ? "запись" : "нет записи")
                    + " · Распознавание — " + (state.engineReady ? "готово" : "не готово")
                    + " · ECarX — " + carLabel(car);
            Usage usage = new Usage(app);
            if (usage.enabled("wakeHistory")) {
                var prefs = app.getSharedPreferences("private_usage", Context.MODE_PRIVATE);
                var reports = UsageData.prepend(UsageData.list(prefs.getString("checks", "[]")), wakeReport, 10);
                prefs.edit().putString("checks", reports.toString()).apply();
            }
            android.util.Log.i("GvaHealth", wakeReport);
        });
    }

    static void checkAudio(Context context, Consumer<String> callback) {
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable timeout = () -> {
            if (done.compareAndSet(false, true)) callback.accept("Аудиосистема не ответила за 4 секунды");
        };
        main.postDelayed(timeout, 4000);
        AUDIO.execute(() -> {
            if (done.get()) return;
            String report = audioReport(app, false);
            main.post(() -> {
                main.removeCallbacks(timeout);
                if (done.compareAndSet(false, true)) callback.accept(report);
            });
        });
    }

    private static String audioReport(Context app, boolean export) {
        StringBuilder report = new StringBuilder("Аудиосистема");
        try {
            android.media.AudioManager audio = app.getSystemService(android.media.AudioManager.class);
            int stream = android.media.AudioManager.STREAM_MUSIC;
            report.append("\nМузыка — ").append(audio.getStreamVolume(stream)).append("/")
                    .append(audio.getStreamMaxVolume(stream));
            CarAdapter car = activeCar;
            report.append("\nOneOS — ").append(car == null ? "служба помощника выключена" : car.audioSource());
            report.append("\nПоследний запрос аудиофокуса — ")
                    .append(com.geely.voiceassistant.voice.SessionAudio.lastFocus());
            report.append("\nВозврат аудиофокуса — ")
                    .append(com.geely.voiceassistant.voice.SessionAudio.lastReturn());
            report.append("\nПоследнее приглушение — ")
                    .append(com.geely.voiceassistant.voice.SessionAudio.lastDuck());
            report.append("\nМедиасессии — ");
            if (!NotificationAccess.enabled(app)) report.append("нет доступа к уведомлениям");
            else {
                android.media.session.MediaSessionManager sessions =
                        app.getSystemService(android.media.session.MediaSessionManager.class);
                var controllers = sessions.getActiveSessions(new android.content.ComponentName(app, MediaListenerService.class));
                report.append(controllers.size());
                if (!export) for (var controller : controllers) report.append("\n").append(controller.getPackageName());
            }
        } catch (RuntimeException unavailable) {
            report.append(" · данные недоступны");
        }
        SettingsStore settings = new SettingsStore(app);
        report.append("\nCarPlay — ").append(com.geely.voiceassistant.command.ScreenModule.availability(app, settings, true));
        report.append("\nAndroid Auto — ").append(com.geely.voiceassistant.command.ScreenModule.availability(app, settings, false));
        if (!export) report.append("\nНаличие приложения не подтверждает подключение телефона.");
        if (com.geely.voiceassistant.voice.SessionAudio.interrupted(app))
            report.append("\nПроверьте громкость после прерванного прослушивания.");
        return report.toString();
    }

    // Only used by the report writer. A stalled OneOS binder must not block export.
    static String exportAudio(Context context) {
        var task = AUDIO.submit(() -> audioReport(context, true));
        try {
            return task.get(3, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException unavailable) {
            task.cancel(false);
        }
        return "Аудиосистема не ответила";
    }

    enum Car { CHECKING, DISABLED, READY, UNAVAILABLE, TIMEOUT }

    // One read on entry or explicit refresh. Never send a test command to the vehicle.
    static void checkCar(Context context, Consumer<Car> callback) {
        Context app = context.getApplicationContext();
        if (!new SettingsStore(app).moduleEnabled("car")) {
            callback.accept(Car.DISABLED);
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        java.util.concurrent.atomic.AtomicBoolean finished = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable timeout = () -> {
            if (finished.compareAndSet(false, true)) callback.accept(Car.TIMEOUT);
        };
        main.postDelayed(timeout, 4000);
        CHECKS.execute(() -> {
            if (finished.get()) return;
            boolean ok;
            try {
                ok = new CarAdapter(app).readStatus().ok;
            } catch (RuntimeException unavailable) {
                ok = false;
            }
            Car result = ok ? Car.READY : Car.UNAVAILABLE;
            main.post(() -> {
                main.removeCallbacks(timeout);
                if (finished.compareAndSet(false, true)) callback.accept(result);
            });
        });
    }

    static String carLabel(Car state) {
        return switch (state) {
            case CHECKING -> "Проверка…";
            case READY -> "Есть данные";
            case DISABLED -> "Отключён";
            case TIMEOUT -> "Нет ответа";
            case UNAVAILABLE -> "Нет данных";
        };
    }

    static List<AppAccess> relevant(boolean enabled, boolean calls, boolean player, boolean pause) {
        List<AppAccess> result = new ArrayList<>();
        if (!enabled) return result;
        result.add(AppAccess.MIC);
        result.add(AppAccess.NOTIFICATIONS);
        if (calls) {
            result.add(AppAccess.CONTACTS);
            result.add(AppAccess.CALLS);
            result.add(AppAccess.PHONE_STATE);
        }
        if (player || pause) result.add(AppAccess.MEDIA);
        return result;
    }

    static String missing(Context context, SettingsStore settings) {
        List<String> names = new ArrayList<>();
        for (AppAccess item : relevant(settings.assistantEnabled(), settings.moduleEnabled("calls"),
                settings.moduleEnabled("player"), SettingsStore.OTHER_AUDIO_PAUSE.equals(settings.otherAudioMode()))) {
            if (item.status(context) == AppAccess.Status.MISSING) names.add(item.title);
        }
        return String.join(" · ", names);
    }

    static boolean ready(boolean enabled, AssistantState.Snapshot s) {
        return enabled && s.workerAlive && s.foreground && s.engineReady && s.recording && s.error.isEmpty();
    }
}
