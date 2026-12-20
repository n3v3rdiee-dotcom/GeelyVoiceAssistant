package com.geely.voiceassistant.voice;

import com.geely.voiceassistant.Diagnostics;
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
 * Ducking uses transient-may-duck focus. Pause uses media sessions when the listener is enabled.
 */
public final class SessionAudio {
    private static final String TAG = "GvaSessionAudio";

    private final Context context;
    private final AudioManager audio;
    private AudioFocusRequest focusRequest;
    private boolean held;
    private boolean mediaKeyPaused;
    private final List<MediaController> paused = new ArrayList<MediaController>();

    public SessionAudio(Context context) {
        this.context = context.getApplicationContext();
        this.audio = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    public synchronized void begin(SettingsStore settings) {
        end();
        String mode = settings.otherAudioMode();
        if (SettingsStore.OTHER_AUDIO_OFF.equals(mode) || audio == null) {
            return;
        }
        requestFocus(SettingsStore.OTHER_AUDIO_PAUSE.equals(mode));
        if (SettingsStore.OTHER_AUDIO_PAUSE.equals(mode)) {
            pausePlaying();
            if (paused.isEmpty() && audio.isMusicActive()) {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
                mediaKeyPaused = true;
                Log.i(TAG, "media pause key sent");
            }
        }
        held = true;
        Diagnostics.record(Event.AUDIO_HELD);
        Log.i(TAG, "other audio held mode=" + mode);
    }

    /** Explicit playback commands override our temporary pause for that player. */
    public synchronized void playbackChanged(MediaController player) {
        paused.removeIf(controller -> controller.getSessionToken().equals(player.getSessionToken()));
        mediaKeyPaused = false;
    }

    public synchronized void end() {
        if (!held && focusRequest == null && paused.isEmpty()) {
            return;
        }
        resumePaused();
        if (mediaKeyPaused) {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
            mediaKeyPaused = false;
            Log.i(TAG, "media play key sent");
        }
        abandonFocus();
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
            } else {
                Diagnostics.record(Event.FOCUS_DENIED);
            }
        } catch (RuntimeException error) {
            Diagnostics.record(Event.AUDIO_ERROR);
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

    private void pausePlaying() {
        paused.clear();
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (manager == null) {
                return;
            }
            ComponentName listener = new ComponentName(context, MediaListenerService.class);
            List<MediaController> sessions = manager.getActiveSessions(listener);
            for (MediaController controller : sessions) {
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

    private void dispatchMediaKey(int keyCode) {
        if (audio == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        try {
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
        } catch (RuntimeException error) {
            Log.w(TAG, "media key failed", error);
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
