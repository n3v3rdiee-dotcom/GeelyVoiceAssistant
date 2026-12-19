package com.geely.voiceassistant.voice;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class Speaker {
    private TextToSpeech tts;
    private volatile boolean ready;

    public void start(Context context) {
        tts = new TextToSpeech(context.getApplicationContext(), status -> {
            ready = status == TextToSpeech.SUCCESS;
            if (ready && tts != null) {
                tts.setLanguage(new Locale("ru", "RU"));
            }
        });
    }

    public boolean available() {
        return ready && tts != null;
    }

    public void speakAndWait(String text) {
        if (!available() || text == null || text.isEmpty()) {
            return;
        }
        CountDownLatch done = new CountDownLatch(1);
        tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) { }
            @Override public void onDone(String utteranceId) { done.countDown(); }
            @Override public void onError(String utteranceId) { done.countDown(); }
        });
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "gva");
        try {
            done.await(12, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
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
