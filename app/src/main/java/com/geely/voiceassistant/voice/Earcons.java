package com.geely.voiceassistant.voice;

import android.media.AudioManager;
import android.media.ToneGenerator;

public final class Earcons {
    private Earcons() {
    }

    public static void play(boolean enabled, int tone) {
        if (!enabled) {
            return;
        }
        ToneGenerator generator = null;
        try {
            generator = new ToneGenerator(AudioManager.STREAM_MUSIC, 70);
            generator.startTone(tone, 120);
            Thread.sleep(140);
        } catch (Exception ignored) {
        } finally {
            if (generator != null) {
                generator.release();
            }
        }
    }
}
