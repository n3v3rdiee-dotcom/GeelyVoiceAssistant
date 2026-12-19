package com.geely.voiceassistant.voice;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class Speaker {
    private volatile TextToSpeech tts;
    private volatile boolean ready;

    public void start(Context context) {
        tts = new TextToSpeech(context.getApplicationContext(), status -> {
            TextToSpeech current = tts;
            ready = status == TextToSpeech.SUCCESS && current != null
                    && current.setLanguage(new Locale("ru", "RU")) >= 0;
        });
    }

    public boolean available() {
        return ready && tts != null;
    }

    public boolean speakAndWait(String text, BooleanSupplier cancelled) {
        TextToSpeech current = tts;
        if (!ready || current == null || text == null || text.isEmpty()) {
            return false;
        }
        CountDownLatch done = new CountDownLatch(1);
        AtomicBoolean success = new AtomicBoolean();
        String id = java.util.UUID.randomUUID().toString();
        current.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) { }
            @Override public void onDone(String utteranceId) {
                if (id.equals(utteranceId)) {
                    success.set(true);
                    done.countDown();
                }
            }
            @Override public void onStop(String utteranceId, boolean interrupted) {
                if (id.equals(utteranceId)) {
                    done.countDown();
                }
            }
            @Override public void onError(String utteranceId) {
                if (id.equals(utteranceId)) {
                    done.countDown();
                }
            }
        });
        if (cancelled.getAsBoolean()
                || current.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
            return false;
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        try {
            while (!cancelled.getAsBoolean() && System.nanoTime() < deadline) {
                if (done.await(80, TimeUnit.MILLISECONDS)) {
                    return success.get();
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        current.stop();
        return false;
    }

    public void stop() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        ready = false;
    }
}
