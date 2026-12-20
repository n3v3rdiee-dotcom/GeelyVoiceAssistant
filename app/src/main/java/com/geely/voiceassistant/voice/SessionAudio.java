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
import java.util.ArrayList;
import java.util.List;

/**
 * Holds other audio quiet for one listen session, then puts it back.
 * Prefer the current OneOS tuner, then Android sessions and explicit media keys.
 */
public final class SessionAudio {
    private static final String TAG = "GvaSessionAudio";

    private final Context context;
    private final AudioManager audio;
    private AudioFocusRequest focusRequest;
    private static volatile String lastFocus = "не запрашивался";
    public static String lastFocus() { return lastFocus; }
    private boolean held;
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
    private final List<MediaController> paused = new ArrayList<MediaController>();

    private final CarAdapter car;
    private boolean radioPaused;
    private final VolumeHold volume = new VolumeHold();

    public SessionAudio(Context context, CarAdapter car) {
        this.car = car;
        this.context = context.getApplicationContext();
        this.audio = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    public synchronized void begin(SettingsStore settings) {
        end();
        String mode = settings.otherAudioMode();
        if (SettingsStore.OTHER_AUDIO_OFF.equals(mode) || audio == null) {
            return;
        }
        held = true;
        try {
            if (SettingsStore.OTHER_AUDIO_PAUSE.equals(mode)) {
                RadioResult result = car.radioPlayback(false);
                radioPaused = result == RadioResult.CHANGED;
                if (result == RadioResult.UNAVAILABLE || result == RadioResult.REJECTED) {
                    pausePlaying();
                    if (paused.isEmpty() && audio.isMusicActive()) {
                        mediaKeyPaused = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
                    }
                    if (paused.isEmpty()) requestFocus(true);
                }
            } else {
                requestFocus(false);
                // Some head units grant focus but do not attenuate their native player.
                if (!audio.isVolumeFixed() && !audio.isStreamMute(AudioManager.STREAM_MUSIC)) {
                    int stream = AudioManager.STREAM_MUSIC;
                    int target = volume.lower(audio.getStreamVolume(stream), audio.getStreamMinVolume(stream), settings.duckPercent());
                    if (target >= 0) {
                        audio.setStreamVolume(stream, target, 0);
                        marked = true;
                        context.getSharedPreferences(RECOVERY, Context.MODE_PRIVATE).edit()
                                .putInt("temporary", target).apply();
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

    public synchronized void restoreVolume() {
        if (audio == null || !held) return;
        try {
            int stream = AudioManager.STREAM_MUSIC;
            int original = volume.release(audio.isStreamMute(stream) ? -1 : audio.getStreamVolume(stream));
            if (original >= 0) audio.setStreamVolume(stream, original, 0);
            if (marked) {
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
        boolean alreadyPaused = radioPaused || pausedByKey || !paused.isEmpty();
        MediaController previous = paused.isEmpty() ? null : paused.get(0);
        radioPaused = mediaKeyPaused = false;
        paused.clear();
        abandonFocus();
        RadioResult result = car.radioPlayback(play);
        if (result == RadioResult.CHANGED || result == RadioResult.UNCHANGED) return true;
        if (result == RadioResult.REJECTED) return false;
        if (!play && alreadyPaused) return true;
        if (play && pausedByKey) return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
        try {
            MediaController target = previous;
            List<MediaController> list = controllers();
            for (MediaController candidate : list) {
                PlaybackState state = candidate.getPlaybackState();
                if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                    target = candidate;
                    break;
                }
            }
            if (target == null && play && !list.isEmpty()) target = list.get(0);
            if (target != null) {
                if (play) target.getTransportControls().play();
                else target.getTransportControls().pause();
                return true;
            }
        } catch (RuntimeException unavailable) {
            Log.i(TAG, "using Android media key");
        }
        return dispatchMediaKey(play ? KeyEvent.KEYCODE_MEDIA_PLAY : KeyEvent.KEYCODE_MEDIA_PAUSE);
    }

    public synchronized void end() {
        if (!held) return;
        restoreVolume();
        abandonFocus();
        if (radioPaused) car.radioPlayback(true);
        radioPaused = false;
        resumePaused();
        if (mediaKeyPaused) {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
            mediaKeyPaused = false;
        }
        held = false;
        Diagnostics.record(Event.AUDIO_RELEASED);
        Log.i(TAG, "other audio restored");
    }

    private void requestFocus(boolean exclusive) {
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build();
            int gain = exclusive
                    ? AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                    : AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK;
            AudioFocusRequest request = new AudioFocusRequest.Builder(gain)
                    .setAudioAttributes(attributes)
                    .setOnAudioFocusChangeListener(change -> { })
                    .build();
            if (audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                focusRequest = request;
                lastFocus = exclusive ? "выдан для паузы" : "выдан для приглушения";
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

    private void abandonFocus() {
        try {
            if (focusRequest != null) {
                audio.abandonAudioFocusRequest(focusRequest);
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "audio focus abandon failed", error);
        }
        focusRequest = null;
    }

    private List<MediaController> controllers() {
        MediaSessionManager manager = context.getSystemService(MediaSessionManager.class);
        if (manager == null) return java.util.Collections.emptyList();
        return manager.getActiveSessions(new ComponentName(context, MediaListenerService.class));
    }

    private void pausePlaying() {
        paused.clear();
        try {
            for (MediaController controller : controllers()) {
                PlaybackState state = controller.getPlaybackState();
                if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                    controller.getTransportControls().pause();
                    paused.add(controller);
                }
            }
            Log.i(TAG, "paused sessions=" + paused.size());
        } catch (SecurityException error) {
            Log.w(TAG, "media pause needs notification access");
            Log.i(TAG, "paused sessions=0");
        } catch (RuntimeException error) {
            Log.w(TAG, "media pause failed", error);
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

    private void resumePaused() {
        for (MediaController controller : paused) {
            try {
                controller.getTransportControls().play();
            } catch (RuntimeException error) {
                Diagnostics.record(Event.AUDIO_ERROR);
                Log.w(TAG, "media resume failed", error);
            }
        }
        paused.clear();
    }
}
