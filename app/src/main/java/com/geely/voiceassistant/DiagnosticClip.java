package com.geely.voiceassistant;

import android.os.SystemClock;
import com.geely.voiceassistant.voice.WavWriter;
import java.io.File;
import java.util.Arrays;

/** Explicit foreground debug capture, fed by the existing worker only. */
final class DiagnosticClip {
    private static final int RATE = 16000;
    private static volatile short[] data;
    private static int used;
    private static long deadline;
    private static boolean saving;
    private static String status = "";

    private DiagnosticClip() {}

    static synchronized void start() {
        if (!BuildConfig.DEBUG || saving || data != null) return;
        used = 0;
        data = new short[12 * RATE];
        deadline = SystemClock.elapsedRealtime() + 16000;
        status = "Ожидание микрофона";
    }

    static boolean active() { return data != null; }

    static synchronized String status() {
        if (active() && SystemClock.elapsedRealtime() > deadline) cancel();
        return status;
    }

    static synchronized void cancel() {
        if (data == null) return;
        Arrays.fill(data, (short)0);
        data = null;
        status = "Запись отменена";
    }

    static synchronized void accept(File dir, short[] frame, int count) {
        if (data == null) return;
        if (SystemClock.elapsedRealtime() > deadline) {
            cancel();
            return;
        }
        int n = Math.min(count, data.length - used);
        System.arraycopy(frame, 0, data, used, n);
        used += n;
        status = "Идёт запись · осталось " + ((data.length - used + RATE - 1) / RATE) + " с";
        if (used < data.length) return;
        short[] result = data;
        data = null;
        saving = true;
        status = "Сохранение";
        new Thread(() -> {
            File file = new File(dir, "voice-" + System.currentTimeMillis() + ".wav");
            String message;
            try {
                WavWriter.write(file, result);
                message = "Сохранено локально · no_backup/" + file.getName();
            } catch (Exception error) {
                file.delete();
                message = "Не удалось сохранить WAV";
            } finally {
                Arrays.fill(result, (short)0);
            }
            synchronized (DiagnosticClip.class) {
                saving = false;
                status = message;
            }
        }, "gva-save-sample").start();
    }
}
