package com.geely.voiceassistant.voice;

import com.geely.voiceassistant.Diagnostics;
import com.geely.voiceassistant.Diagnostics.Event;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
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

public final class Speaker implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String TAG = "GvaVoice";

    private final Handler main = new Handler(Looper.getMainLooper());
    private Context app;
    private SettingsStore settings;
    private int generation;
    private boolean stopped;
    private volatile TextToSpeech tts;
    private volatile boolean ready;
    private volatile boolean connecting;

    public void start(Context context) {
        app = context.getApplicationContext();
        settings = new SettingsStore(app);
        settings.raw().registerOnSharedPreferenceChangeListener(this);
        updateConnection();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null || "tts_enabled".equals(key)) updateConnection();
    }

    private synchronized void updateConnection() {
        if (stopped) return;
        if (settings.ttsEnabled()) connect();
        else disconnect();
    }

    public boolean available() {
        return ready && tts != null;
    }

    // Confined to the capture worker. TTS may emit audio before error or cancellation.
    private boolean accepted;
    public boolean acceptedSpeech() { return accepted; }

    public boolean speakAndWait(String text, BooleanSupplier cancelled) {
        accepted = false;
        if (cancelled.getAsBoolean() || !settings.ttsEnabled()) return false;
        try {
            return speak(text, cancelled);
        } catch (RuntimeException failure) {
            Log.w(TAG, "TTS service unavailable", failure);
            return false;
        }
    }

    private boolean speak(String text, BooleanSupplier cancelled) {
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
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.speechVolume() * settings.soundGain() / 10000f);
        if (cancelled.getAsBoolean()
                || current.speak(text, TextToSpeech.QUEUE_FLUSH, params, id) != TextToSpeech.SUCCESS) {
            Log.i(TAG, "reply not spoken: speech request was rejected");
            return false;
        }
        accepted = true;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        try {
            while (current == tts && ready && !cancelled.getAsBoolean() && System.nanoTime() < deadline) {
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
        if (current == tts) current.stop();
        Log.i(TAG, "reply not spoken: speech did not finish");
        return false;
    }

    public synchronized void stop() {
        stopped = true;
        if (settings != null) settings.raw().unregisterOnSharedPreferenceChangeListener(this);
        disconnect();
    }

    private void disconnect() {
        generation++;
        connecting = false;
        ready = false;
        TextToSpeech old = tts;
        tts = null;
        if (old == null) return;
        try {
            old.stop();
        } catch (RuntimeException error) {
            Log.w(TAG, "TTS stop failed", error);
        }
        try {
            old.shutdown();
        } catch (RuntimeException error) {
            Log.w(TAG, "TTS shutdown failed", error);
        }
    }

    private synchronized void connect() {
        if (stopped || connecting || available() || !settings.ttsEnabled()) return;
        disconnect();
        connecting = true;
        int token = generation;
        try {
            // Some engines report failure before their constructor returns.
            tts = new TextToSpeech(app, status -> main.post(() -> initialized(token, status)));
        } catch (RuntimeException failure) {
            connecting = false;
            Diagnostics.record(Event.TTS_FAILED);
            Log.w(TAG, "TTS connection failed", failure);
        }
    }

    private synchronized void initialized(int token, int status) {
        if (token != generation || stopped) return;
        try {
            if (status != TextToSpeech.SUCCESS || tts == null) {
                Log.w(TAG, "tts init failed status=" + status);
                return;
            }
            int language = tts.setLanguage(new Locale("ru", "RU"));
            if (language < 0) {
                Log.w(TAG, "tts russian unavailable result=" + language + ", using the engine language");
            }
            applyAudioChannel(tts);
            ready = true;
            Diagnostics.record(Event.TTS_READY);
            Log.i(TAG, "tts ready language=" + language);
        } catch (RuntimeException failure) {
            Log.w(TAG, "TTS initialization failed", failure);
        } finally {
            connecting = false;
            if (!ready) {
                Diagnostics.record(Event.TTS_FAILED);
                disconnect();
            }
        }
    }

    /** Same routing Jarvis uses: audio_channel 3 is the music stream, otherwise the phone stream. */
    private void applyAudioChannel(TextToSpeech current) {
        int channel = settings.audioChannel();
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
            while (connecting && !available() && !cancelled.getAsBoolean() && System.nanoTime() < deadline) {
                Thread.sleep(50);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
