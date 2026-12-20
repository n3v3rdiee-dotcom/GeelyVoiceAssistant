package com.geely.voiceassistant.voice;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

public final class Earcons {
    private Earcons() {
    }

    // 25% preserves the original peak of 2800 * 0.35. Only this track changes.
    static int peak(int percent) {
        int level = Math.max(1, Math.min(100, percent));
        return Math.round(15680f * level * level / 10000f);
    }

    public static void playStart(boolean enabled, int percent, int tone) {
        if (!enabled) {
            return;
        }
        int sampleRate = 16000;
        int durationMs = 70;
        int count = sampleRate * durationMs / 1000;
        int amplitude = peak(percent);
        short[] samples = new short[count];
        for (int i = 0; i < count; i++) {
            double fade = 1.0;
            int edge = sampleRate * 12 / 1000;
            if (i < edge) {
                fade = i / (double) edge;
            } else if (i > count - edge) {
                fade = (count - i) / (double) edge;
            }
            // Linear sweep from 480 to 960 Hz, or a fixed tone.
            double frequency = tone == 2 ? 480.0 + 240.0 * i / count : tone == 1 ? 440.0 : 620.0;
            double wave = Math.sin(2.0 * Math.PI * frequency * i / sampleRate);
            samples[i] = (short) (wave * fade * amplitude);
        }
        AudioTrack track = null;
        try {
            int bytes = count * 2;
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(bytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
            track.write(samples, 0, samples.length);
            track.play();
            Thread.sleep(durationMs + 20);
        } catch (Exception ignored) {
        } finally {
            if (track != null) {
                track.release();
            }
        }
    }
}
