package com.geely.voiceassistant.speech;

import android.content.Context;
import android.content.ContextWrapper;
import android.os.Debug;
import com.geely.voiceassistant.voice.WakeTurn;
import com.geely.voiceassistant.voice.WakeInput;
import com.geely.voiceassistant.command.CommandRouter;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.car.CarAdapter;
import java.io.DataInputStream;
import java.io.BufferedInputStream;

/** Isolated emulator process. No service or dispatch. */
public final class Lab {
    static int paths;
    static float score;
    static boolean wake;
    static String wakePhrase, terms;
    static String bias() { return score == 0 ? "" : wake ? wakePhrase : terms; }

    public static void main(String[] args) {
        try { run(args); }
        catch (Throwable failure) {
            failure.printStackTrace(System.err);
            System.exit(1);
        }
    }

    private static void run(String[] args) throws Exception {
        android.os.Looper.prepareMainLooper();
        Class<?> activity = Class.forName("android.app.ActivityThread");
        Object thread = activity.getMethod("systemMain").invoke(null);
        Context system = (Context) activity.getMethod("getSystemContext").invoke(thread);
        Context context = new ContextWrapper(system.createPackageContext("com.geely.voiceassistant", 0)) {
            @Override public Context getApplicationContext() { return this; }
        };
        paths = Integer.parseInt(args[0]);
        score = Float.parseFloat(args[1]);
        wakePhrase = "привет джилли";
        terms = "кондиционер/температура/обдув/вентиляция/подогрев/руля/сиденья/стекла/дворники/щетки/зеркала/багажник/громкость/музыка/радио/трек/карплей/навигатор/маршрут/андроид авто";
        if (paths > 1 && (int)android.content.res.AssetManager.class
                .getMethod("addAssetPath", String.class).invoke(context.getAssets(),args[2]) == 0)
            throw new IllegalStateException("Cannot load lab vocab");
        SherpaEngine engine = new SherpaEngine(context.getAssets());
        if (!engine.start()) throw new IllegalStateException(engine.status());
        CommandRouter router = new CommandRouter(context, new SettingsStore(context),
                new UserLibrary(context), new CarAdapter(context));
        DataInputStream input = new DataInputStream(new BufferedInputStream(System.in));
        short[] frame = new short[1600];
        byte[] bytes = new byte[3200];
        long cpu = android.os.Process.getElapsedCpuTime();
        long peak = 0;
        for (int frames; (frames = input.readInt()) != 0;) {
            int id = input.readInt();
            if (id == 100) {
                checkBackground(input, engine, frames, frame, bytes);
                continue;
            }
            wake = id <= 4 || id > 26;
            engine.stopStreamForLab();
            engine.resetUtterance();
            boolean done = false, previewWake = false;
            long nanos = 0, finish = 0;
            String text = "";
            int used = 0;
            for (int i = 1; i <= frames; i++) {
                input.readFully(bytes);
                if (done) continue;
                for (int k = 0; k < frame.length; k++)
                    frame[k] = (short)((bytes[k*2] & 255) | (bytes[k*2+1] << 8));
                long start = System.nanoTime();
                engine.accept(frame, frame.length);
                if (wake && WakeTurn.of(engine.partial(),wakePhrase).matched) previewWake = true;
                if (engine.endpoint() && !engine.partial().isEmpty()) {
                    long t = System.nanoTime();
                    text = engine.finishReviewed(wake ? wakePhrase : null);
                    finish = System.nanoTime() - t;
                    done = true;
                }
                nanos += System.nanoTime() - start;
                used++;
            }
            peak = Math.max(peak, Debug.getPss());
            WakeTurn turn = WakeTurn.of(text,wakePhrase);
            String preview = (id > 26 ? "" : router.preview(turn.matched ? turn.suffix : text)).replace("\n","/");
            System.out.println("L\t"+id+"\t"+used+"\t"+nanos+"\t"+finish+"\t"+
                previewWake+"\t"+turn.matched+"\t"+text+"\t"+(id > 26 ? "-" : preview));
        }
        System.out.println("M\t"+(android.os.Process.getElapsedCpuTime()-cpu)+"\t"+peak);
        engine.stop();
    }

    // A continuous stream with the same history and partial/final wake checks as the service.
    private static void checkBackground(DataInputStream input, SherpaEngine engine, int frames,
                                        short[] frame, byte[] bytes) throws Exception {
        wake = true;
        engine.stopStreamForLab();
        engine.resetUtterance();
        WakeInput history = new WakeInput();
        int previews = 0, confirmed = 0;
        boolean active = false;
        for (int i = 0; i < frames; i++) {
            input.readFully(bytes);
            for (int k = 0; k < frame.length; k++)
                frame[k] = (short)((bytes[k*2] & 255) | (bytes[k*2+1] << 8));
            if (!history.accept(engine, frame, frame.length)) continue;
            boolean endpoint = engine.endpoint();
            String heard = endpoint ? engine.finishReviewed(wakePhrase) : engine.partial();
            boolean matched = history.match(heard, wakePhrase).matched;
            if (endpoint) {
                if (matched || engine.lastRejection() != SpeechEngine.Rejection.NONE) confirmed++;
                active = false;
                history.finish(matched);
            } else if (matched && !active) {
                active = true;
                previews++;
            }
        }
        System.out.println("B\t" + frames + "\t" + previews + "\t" + confirmed);
    }
}
