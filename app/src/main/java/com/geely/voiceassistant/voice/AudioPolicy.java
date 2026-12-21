package com.geely.voiceassistant.voice;

import android.media.AudioManager;
import android.media.session.PlaybackState;

final class AudioPolicy {
    enum Focus {
        DUCK, PAUSE, VOICE, MUSIC;

        boolean systemOnly() { return this == VOICE || this == MUSIC; }
        int gain() {
            return this == DUCK ? AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                    : AudioManager.AUDIOFOCUS_GAIN_TRANSIENT;
        }
    }

    static Focus duck(boolean experimental, int channel) {
        if (!experimental) return Focus.DUCK;
        return channel == AudioManager.STREAM_MUSIC ? Focus.MUSIC : Focus.VOICE;
    }

    static boolean sourceChanged(int before, int now) {
        return before >= 0 && now >= 0 && before != now;
    }

    static boolean mayResume(int state, boolean otherPlaying, boolean present) {
        return present && !otherPlaying && state == PlaybackState.STATE_PAUSED;
    }

    static int priority(int state, long actions, boolean play) {
        long required = play ? PlaybackState.ACTION_PLAY : PlaybackState.ACTION_PAUSE;
        if (actions != 0 && (actions & (required | PlaybackState.ACTION_PLAY_PAUSE)) == 0) return 0;
        if (state == PlaybackState.STATE_PLAYING) return 3;
        if (state == PlaybackState.STATE_BUFFERING || state == PlaybackState.STATE_CONNECTING) return 2;
        return play && (state == PlaybackState.STATE_PAUSED || state == PlaybackState.STATE_STOPPED) ? 1 : 0;
    }
}
