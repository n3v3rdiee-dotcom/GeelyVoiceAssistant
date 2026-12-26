package com.geely.voiceassistant.speech;

import android.content.Context;
import android.content.ContextWrapper;
import android.os.Debug;
import com.geely.voiceassistant.voice.WakeTurn;
import com.geely.voiceassistant.command.CommandRouter;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.car.CarAdapter;
import java.io.DataInputStream;
import java.io.BufferedInputStream;

/** Standalone emulator process. No service, microphone, dispatch or vehicle writes. */
public final class Replay {
    public static void main(String[] args) throws Exception {
        android.os.Looper.prepareMainLooper();
        Class<?> activity = Class.forName("android.app.ActivityThread");
        Object thread = activity.getMethod("systemMain").invoke(null);
        Context system = (Context) activity.getMethod("getSystemContext").invoke(thread);
        Context context = new ContextWrapper(system.createPackageContext("com.geely.voiceassistant", 0)) {
            @Override public Context getApplicationContext() { return this; }
        };
        SherpaEngine engine = new SherpaEngine(context.getAssets());
        if (!engine.start()) throw new IllegalStateException(engine.status());
        CommandRouter router = new CommandRouter(context, new SettingsStore(context),
                new UserLibrary(context), new CarAdapter(context));
        DataInputStream input = new DataInputStream(new BufferedInputStream(System.in));
        short[] frame = new short[1600];
        byte[] bytes = new byte[3200];
        int wakeCount = Integer.parseInt(args[0]);
        int wakeEnd = Integer.parseInt(args[1]);
        boolean legacy = Boolean.parseBoolean(args[2]);
        boolean matrix = args.length > 4 && args[4].equals("matrix");
        boolean natural = Boolean.parseBoolean(args[3]);
        long cpu = android.os.Process.getElapsedCpuTime();
        int peak = 0;
        for (int frames; (frames = input.readInt()) != 0;) {
            int id = input.readInt();
            boolean done = false;
            engine.resetUtterance();
            for (int i = 1; i <= frames; i++) {
                input.readFully(bytes);
                if (done) continue;
                for (int k = 0; k < frame.length; k++)
                    frame[k] = (short)((bytes[k*2] & 255) | (bytes[k*2+1] << 8));
                engine.accept(frame, frame.length);
                if (id == 0 || natural) {
                    if (!engine.endpoint() || (id != 0 && engine.partial().isEmpty())) continue;
                } else if (i != frames) continue;
                done = id != 0;
                long start = System.nanoTime();
                boolean waking = id == 0 ? i <= wakeEnd : id <= wakeCount;
                String text = legacy ? engine.finishUtterance()
                        : engine.finishReviewed(waking ? "привет джилли" : null);
                long us = (System.nanoTime()-start)/1000;
                WakeTurn wake = WakeTurn.of(text,"привет джилли");
                String preview = router.preview(wake.matched ? wake.suffix : text).replace("\n","/");
                System.out.println("R\t"+id+"\t"+i+"\t"+us+"\t"+text+"\t"+preview+(matrix ? "\t"+wake.matched : ""));
            }
            if (id != 0 && !done)
                System.out.println("R\t"+id+"\t"+frames+"\t0\t\tNO_ENDPOINT"+(matrix ? "\tfalse" : ""));
            peak = Math.max(peak, (int)Debug.getPss());
        }
        System.out.println("M\t"+(android.os.Process.getElapsedCpuTime()-cpu)+"\t"+peak);
        engine.stop();
    }
}
