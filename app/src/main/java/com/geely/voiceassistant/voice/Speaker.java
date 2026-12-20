package com.geely.voiceassistant.voice;

import com.geely.voiceassistant.Diagnostics;
import com.geely.voiceassistant.Diagnostics.Event;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import com.geely.voiceassistant.store.SettingsStore;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class Speaker {
    private static final String TAG = "GvaVoice";

    private Context app;
    private volatile TextToSpeech tts;
    private volatile boolean ready;
    private volatile boolean connecting;

    public void start(Context context) {
        app = context.getApplicationContext();
        connect();
    }

    public boolean available() {
        return ready && tts != null;
    }

    public boolean speakAndWait(String text, BooleanSupplier cancelled) {
        if (!available()) {
            connect();
            waitUntilReady(cancelled);
        }
        TextToSpeech current = tts;
        if (!ready || current == null || text == null || text.isEmpty()) {
            Log.i(TAG, "reply not spoken: speech engine is not ready");
            return false;
        }
        CountDownLatch done = new CountDownLatch(1);
        AtomicBoolean success = new AtomicBoolean();
        String id = java.util.UUID.randomUUID().toString();
        current.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) {
                if (id.equals(utteranceId)) {
                    Log.i(TAG, "reply speech started");
                }
            }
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
                    Log.w(TAG, "reply speech failed");
                    done.countDown();
                }
            }
        });
        applyAudioChannel(current);
        android.os.Bundle params = new android.os.Bundle();
        SettingsStore settings = new SettingsStore(app);
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.speechVolume() * settings.soundGain() / 10000f);
        if (cancelled.getAsBoolean()
                || current.speak(text, TextToSpeech.QUEUE_FLUSH, params, id) != TextToSpeech.SUCCESS) {
            Log.i(TAG, "reply not spoken: speech request was rejected");
            return false;
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        try {
            while (!cancelled.getAsBoolean() && System.nanoTime() < deadline) {
                if (done.await(80, TimeUnit.MILLISECONDS)) {
                    if (success.get()) {
                        Log.i(TAG, "reply spoken");
                    }
                    return success.get();
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        current.stop();
        Log.i(TAG, "reply not spoken: speech did not finish");
        return false;
    }

    public void stop() {
        connecting = false;
        ready = false;
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
    }

    private synchronized void connect() {
        if (app == null || connecting || available()) {
            return;
        }
        connecting = true;
        ready = false;
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
        tts = new TextToSpeech(app, status -> {
            TextToSpeech current = tts;
            if (status != TextToSpeech.SUCCESS || current == null) {
                ready = false;
                connecting = false;
                Diagnostics.record(Event.TTS_FAILED);
                Log.w(TAG, "tts init failed status=" + status);
                return;
            }
            int language = current.setLanguage(new Locale("ru", "RU"));
            if (language < 0) {
                Log.w(TAG, "tts russian unavailable result=" + language + ", using the engine language");
            }
            applyAudioChannel(current);
            ready = true;
            connecting = false;
            Diagnostics.record(Event.TTS_READY);
            Log.i(TAG, "tts ready language=" + language);
        });
    }

    /** Same routing Jarvis uses: audio_channel 3 is the music stream, otherwise the phone stream. */
    private void applyAudioChannel(TextToSpeech current) {
        if (app == null || current == null) {
            return;
        }
        int channel = new SettingsStore(app).audioChannel();
        int stream = channel == 3 ? AudioManager.STREAM_MUSIC : AudioManager.STREAM_VOICE_CALL;
        current.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setLegacyStreamType(stream)
                .build());
        Log.i(TAG, "tts audio channel=" + channel + " stream=" + stream);
    }

    private void waitUntilReady(BooleanSupplier cancelled) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        try {
            while (!available() && !cancelled.getAsBoolean() && System.nanoTime() < deadline) {
                Thread.sleep(50);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
