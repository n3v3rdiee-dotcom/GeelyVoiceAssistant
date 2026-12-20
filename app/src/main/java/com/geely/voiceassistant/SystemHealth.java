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
