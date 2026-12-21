package com.geely.voiceassistant.voice;

import com.geely.voiceassistant.Diagnostics;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.car.CarAdapter.RadioResult;
import com.geely.voiceassistant.Diagnostics.Event;
import android.content.ComponentName;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.util.Log;
import com.geely.voiceassistant.MediaListenerService;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.AudioPolicy.Focus;
import java.util.List;

/**
 * Holds other audio quiet for one listen session, then puts it back.
 * Prefer one active media session, with OneOS and explicit media keys as fallbacks.
 */
public final class SessionAudio {
    private static final String TAG = "GvaSessionAudio";

    private final Context context;
    private final AudioManager audio;
    private AudioFocusRequest focusRequest;
    private static volatile String lastFocus = "не запрашивался";
    public static String lastFocus() { return lastFocus; }
    private static volatile String lastDuck = "не запрашивалось";
    public static String lastDuck() { return lastDuck; }
    private long verifyAt;
    private int afterWrite;
    private static volatile String lastReturn = "нет данных";
    public static String lastReturn() { return lastReturn; }
    private boolean held;
    private int initialSource = -1;
    private boolean sourceChanged;

    private boolean changedSource() {
        if (!sourceChanged && initialSource >= 0
                && AudioPolicy.sourceChanged(initialSource, car.audioSourceId())) {
            sourceChanged = true;
            Diagnostics.record(Event.AUDIO_SOURCE_CHANGED);
        }
        return sourceChanged;
    }
    private volatile boolean preview;
    private long lease;
    private static final java.util.concurrent.ScheduledThreadPoolExecutor TIMER =
            new java.util.concurrent.ScheduledThreadPoolExecutor(1, r -> new Thread(r, "gva-audio-timeout"));
    static { TIMER.setRemoveOnCancelPolicy(true); }
    private java.util.concurrent.ScheduledFuture<?> expiry;

    private void arm(long millis) {
        if (expiry != null) expiry.cancel(false);
        long token = ++lease;
        expiry = TIMER.schedule(() -> {
            synchronized (this) {
                if (!held || token != lease) return;
                if (!preview) {
                    Diagnostics.record(Event.AUDIO_TIMEOUT);
                    // Never auto-start playback after a stalled worker.
                    paused = null;
                    mediaKeyPaused = radioPaused = false;
                }
                end();
            }
        }, millis, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    public synchronized boolean preview(SettingsStore settings) {
        if (held || audio == null || !settings.assistantEnabled()
                || !SettingsStore.OTHER_AUDIO_DUCK.equals(settings.otherAudioMode())) return false;
        begin(settings, SettingsStore.OTHER_AUDIO_DUCK);
        if (!held) return false;
        preview = true;
        arm(3000);
        long token = lease;
        TIMER.schedule(() -> {
            synchronized (this) {
                if (token == lease && preview) verifyDuck();
            }
        }, 220, java.util.concurrent.TimeUnit.MILLISECONDS);
        return true;
    }

    public void closePreview() {
        if (preview) TIMER.execute(() -> {
            synchronized (this) {
                if (preview) end();
            }
        });
    }

    public synchronized void extend() {
        if (held && !preview) arm(45000);
    }
    private boolean marked;
    private static final String RECOVERY = "duck_recovery";

    // A process killed during ducking cannot safely restore a different route on restart.
    // Detect a remaining temporary level, never raise the stream from this check.
    public static void checkInterrupted(Context app) {
        var prefs = app.getSharedPreferences(RECOVERY, Context.MODE_PRIVATE);
        int target = prefs.getInt("temporary", -1);
        if (target < 0) return;
        try {
            AudioManager manager = app.getSystemService(AudioManager.class);
            if (manager == null) return;
            boolean warn = target == manager.getStreamVolume(AudioManager.STREAM_MUSIC);
            prefs.edit().remove("temporary").putBoolean("warning", warn).apply();
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "Cannot check previous media level");
        }
    }

    public static boolean interrupted(Context app) {
        return app.getSharedPreferences(RECOVERY, Context.MODE_PRIVATE).getBoolean("warning", false);
    }

    public static void dismissWarning(Context app) {
        app.getSharedPreferences(RECOVERY, Context.MODE_PRIVATE).edit().remove("warning").apply();
    }

    private boolean mediaKeyPaused;
    private MediaController paused;
    private MediaController beforeFocus;
    private android.media.session.MediaSession.Token lastPaused;
    private long focusGeneration;

    private final CarAdapter car;
    private boolean radioPaused;
    private final VolumeHold volume = new VolumeHold();

    public SessionAudio(Context context, CarAdapter car) {
        this.car = car;
        this.context = context.getApplicationContext();
        this.audio = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    public synchronized void begin(SettingsStore settings) {
        begin(settings, settings.otherAudioMode());
    }

    private void begin(SettingsStore settings, String mode) {
        end();
        if (SettingsStore.OTHER_AUDIO_OFF.equals(mode) || audio == null) {
            return;
        }
        held = true;
        sourceChanged = false;
        initialSource = car.audioSourceId();
        extend();
        try {
            if (SettingsStore.OTHER_AUDIO_PAUSE.equals(mode)) {
                MediaController playing = select(false);
                if (send(playing, false)) {
                    paused = playing;
                } else {
                    RadioResult result = car.radioPlayback(false);
                    radioPaused = result == RadioResult.CHANGED;
                    if (result == RadioResult.UNAVAILABLE || result == RadioResult.REJECTED) {
                        if (audio.isMusicActive()) mediaKeyPaused = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
                        requestFocus(Focus.PAUSE);
                    }
                }
            } else {
                Focus policy = AudioPolicy.duck(settings.experimentalDuck(), settings.audioChannel());
                if (policy.systemOnly()) beforeFocus = select(false);
                requestFocus(policy);
                if (policy.systemOnly()) {
                    lastDuck = "экспериментальное, уровень определяет система";
                    Diagnostics.record(Event.AUDIO_HELD);
                    Log.i(TAG, "system duck " + policy + " " + lastFocus);
                    return;
                }

                lastDuck = "фиксированная громкость или звук выключен";
                // Some head units grant focus but do not attenuate their native player.
                if (!audio.isVolumeFixed() && !audio.isStreamMute(AudioManager.STREAM_MUSIC)) {
                    int stream = AudioManager.STREAM_MUSIC;
                    int initial = audio.getStreamVolume(stream);
                    int target = volume.lower(initial, audio.getStreamMinVolume(stream), settings.duckPercent());
                    lastDuck = "музыка " + initial + (target < 0 ? " (минимум)" : " → " + target);
                    if (target >= 0) {
                        audio.setStreamVolume(stream, target, 0);
                        marked = true;
                        context.getSharedPreferences(RECOVERY, Context.MODE_PRIVATE).edit()
                                .putInt("temporary", target).apply();
                        afterWrite = audio.getStreamVolume(stream);
                        lastDuck += ", сразу " + afterWrite;
                        verifyAt = SystemClock.elapsedRealtime() + 200;
                    }
                }
            }
        } catch (RuntimeException failure) {
            Diagnostics.record(Event.AUDIO_ERROR);
            Log.w(TAG, "temporary audio change failed", failure);
        }
        Diagnostics.record(Event.AUDIO_HELD);
        Log.i(TAG, "other audio held mode=" + mode + " radioPaused=" + radioPaused);
    }

    public synchronized void verifyDuck() {
        if (verifyAt == 0 || SystemClock.elapsedRealtime() < verifyAt) return;
        verifyAt = 0;
        try {
            int stream = AudioManager.STREAM_MUSIC;
            int current = audio.getStreamVolume(stream);
            int target = volume.retryTarget(afterWrite, current);
            if (target >= 0 && !changedSource() && !audio.isVolumeFixed() && !audio.isStreamMute(stream)
                    && audio.getStreamVolume(stream) == current) {
                audio.setStreamVolume(stream, target, 0);
                current = audio.getStreamVolume(stream);
                lastDuck += ", повтор";
                Diagnostics.record(Event.DUCK_RETRY);
            }
            lastDuck += ", при проверке " + current;
            Log.i(TAG, lastDuck);
        } catch (RuntimeException unavailable) {
            Diagnostics.record(Event.AUDIO_ERROR);
        }
    }

    public synchronized void restoreVolume() {
        verifyAt = 0;
        if (audio == null || !held) return;
        try {
            int stream = AudioManager.STREAM_MUSIC;
            boolean switched = marked && changedSource();
            int current = audio.isStreamMute(stream) ? -1 : audio.getStreamVolume(stream);
            int original = volume.release(switched ? -1 : current);
            if (switched) lastDuck += ", источник изменился";
            if (original >= 0) audio.setStreamVolume(stream, original, 0);
            if (marked) {
                lastDuck += ", перед возвратом " + current + (original >= 0
                        ? ", после " + audio.getStreamVolume(stream) : " (без изменения)");
                marked = false;
                context.getSharedPreferences(RECOVERY, Context.MODE_PRIVATE).edit().remove("temporary").apply();
            }
        } catch (RuntimeException failure) {
            volume.release(-1);
            Diagnostics.record(Event.AUDIO_ERROR);
            Log.w(TAG, "volume restore failed", failure);
            if (marked) {
                marked = false;
                checkInterrupted(context);
            }
        }
    }

    /** A spoken playback command takes precedence over resuming a temporary pause. */
    public synchronized boolean setPlayback(boolean play) {
        boolean pausedByKey = mediaKeyPaused;
        boolean pausedRadio = radioPaused;
        MediaController previous = paused;
        radioPaused = mediaKeyPaused = false;
        paused = null;
        if ((pausedRadio || pausedByKey || previous != null || beforeFocus != null) && changedSource()) {
            pausedRadio = pausedByKey = false;
            previous = beforeFocus = null;
        }
        MediaController original = beforeFocus;
        beforeFocus = null;
        abandonFocus();
        if (!play && (pausedByKey || pausedRadio || previous != null)) {
            lastPaused = previous == null ? null : previous.getSessionToken();
            return true;
        }
        if (pausedByKey) return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
        if (previous != null && send(previous, true)) return true;
        if (!pausedRadio) {
            MediaController target = original != null ? original : select(play);
            if (send(target, play)) return true;
        }
        RadioResult result = car.radioPlayback(play);
        if (result == RadioResult.CHANGED || result == RadioResult.UNCHANGED) return true;
        if (result == RadioResult.REJECTED) return false;
        return dispatchMediaKey(play ? KeyEvent.KEYCODE_MEDIA_PLAY : KeyEvent.KEYCODE_MEDIA_PAUSE);
    }

    public synchronized void end() {
        if (!held) return;
        lease++;
        if (expiry != null) expiry.cancel(false);
        expiry = null;
        preview = false;
        restoreVolume();
        abandonFocus();
        if ((radioPaused || paused != null || mediaKeyPaused) && changedSource()) {
            radioPaused = mediaKeyPaused = false;
            paused = null;
        }
        if (radioPaused && select(false) == null) car.radioPlayback(true);
        radioPaused = false;
        if (paused != null && safeToResume(paused)) send(paused, true);
        paused = beforeFocus = null;
        if (mediaKeyPaused) {
            if (select(false) == null) dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
            mediaKeyPaused = false;
        }
        held = false;
        Diagnostics.record(Event.AUDIO_RELEASED);
        Log.i(TAG, "other audio restored");
    }

    private boolean safeToResume(MediaController target) {
        try {
            boolean present = false;
            boolean otherPlaying = false;
            for (MediaController candidate : controllers()) {
                if (candidate.getSessionToken().equals(target.getSessionToken())) present = true;
                else {
                    PlaybackState state = candidate.getPlaybackState();
                    if (state != null && state.getState() == PlaybackState.STATE_PLAYING) otherPlaying = true;
                }
            }
            PlaybackState state = target.getPlaybackState();
            return state != null && AudioPolicy.mayResume(state.getState(), otherPlaying, present);
        } catch (RuntimeException lostSession) {
            return false;
        }
    }

    private void requestFocus(Focus policy) {
        long generation = ++focusGeneration;
        lastReturn = "не освобождался";
        try {
            AudioAttributes.Builder attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
            if (policy.systemOnly()) {
                attributes.setLegacyStreamType(policy == Focus.MUSIC
                        ? AudioManager.STREAM_MUSIC : AudioManager.STREAM_VOICE_CALL);
            }
            AudioFocusRequest request = new AudioFocusRequest.Builder(policy.gain())
                    .setAudioAttributes(attributes.build())
                    .setAcceptsDelayedFocusGain(policy.systemOnly())
                    .setOnAudioFocusChangeListener(change -> focusChanged(generation, change))
                    .build();
            int result = audio.requestAudioFocus(request);
            if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                focusRequest = request;
                Diagnostics.record(Event.FOCUS_GRANTED);
                lastFocus = switch (policy) {
                    case VOICE -> "выдан, голосовой канал";
                    case MUSIC -> "выдан, канал музыки";
                    case PAUSE -> "выдан для паузы";
                    case DUCK -> "выдан для приглушения";
                };
            } else if (result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
                focusRequest = request;
                lastFocus = "отложен";
                Diagnostics.record(Event.FOCUS_DELAYED);
            } else {
                lastFocus = "отклонён";
                Diagnostics.record(Event.FOCUS_DENIED);
            }
        } catch (RuntimeException error) {
            Diagnostics.record(Event.AUDIO_ERROR);
            lastFocus = "ошибка запроса";
            Log.w(TAG, "audio focus request failed", error);
        }
    }

    private synchronized void focusChanged(long generation, int change) {
        if (generation != focusGeneration || focusRequest == null) return;
        if (change == AudioManager.AUDIOFOCUS_GAIN) {
            lastFocus = "получен повторно или после ожидания";
            Diagnostics.record(Event.FOCUS_GAINED);
        } else if (change < 0) {
            lastFocus = change == AudioManager.AUDIOFOCUS_LOSS ? "потерян" : "временно уступлен";
            Diagnostics.record(Event.FOCUS_LOST);
            verifyAt = 0;
            if (change == AudioManager.AUDIOFOCUS_LOSS) {
                beforeFocus = null;
                mediaKeyPaused = false;
                restoreVolume();
                abandonFocus();
            }
        }
    }

    private void abandonFocus() {
        focusGeneration++;
        try {
            if (focusRequest != null) {
                int result = audio.abandonAudioFocusRequest(focusRequest);
                lastReturn = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ? "освобождён" : "отказ";
            }
        } catch (RuntimeException error) {
            lastReturn = "ошибка";
            Diagnostics.record(Event.AUDIO_ERROR);
            Log.w(TAG, "audio focus abandon failed", error);
        }
        focusRequest = null;
    }

    private List<MediaController> controllers() {
        MediaSessionManager manager = context.getSystemService(MediaSessionManager.class);
        if (manager == null) return java.util.Collections.emptyList();
        return manager.getActiveSessions(new ComponentName(context, MediaListenerService.class));
    }

    private MediaController select(boolean play) {
        MediaController best = null;
        MediaController recent = null;
        int score = 0;
        try {
            for (MediaController controller : controllers()) {
                PlaybackState state = controller.getPlaybackState();
                if (state == null) continue;
                int rank = AudioPolicy.priority(state.getState(), state.getActions(), play);
                if (rank == 1 && controller.getSessionToken().equals(lastPaused)) recent = controller;
                if (rank > score) {
                    score = rank;
                    best = controller;
                }
            }
        } catch (RuntimeException unavailable) {
            Log.i(TAG, "media sessions unavailable");
        }
        if (score == 1 && recent != null) return recent;
        // A stale paused player must not start over a tuner without a session.
        return score == 1 && car.fmActive() ? null : best;
    }

    private boolean send(MediaController target, boolean play) {
        if (target == null) return false;
        try {
            if (play) target.getTransportControls().play();
            else target.getTransportControls().pause();
            lastPaused = play ? null : target.getSessionToken();
            return true;
        } catch (RuntimeException failure) {
            Diagnostics.record(Event.AUDIO_ERROR);
            return false;
        }
    }

    private boolean dispatchMediaKey(int keyCode) {
        if (audio == null) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        try {
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
            return true;
        } catch (RuntimeException error) {
            Log.w(TAG, "media key failed", error);
            return false;
        }
    }
}
