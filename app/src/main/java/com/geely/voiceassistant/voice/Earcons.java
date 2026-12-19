package com.geely.voiceassistant.voice;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.ToneGenerator;

public final class Earcons {
    private Earcons() {
    }

    /** Short, quiet start cue. The older ToneGenerator beep stays unused for activation. */
    public static void playStart(boolean enabled) {
        if (!enabled) {
            return;
        }
        android.util.Log.i("GvaVoice", "start cue");
        int sampleRate = 16000;
        int durationMs = 70;
        int count = sampleRate * durationMs / 1000;
        short[] samples = new short[count];
        for (int i = 0; i < count; i++) {
            double fade = 1.0;
            int edge = sampleRate * 12 / 1000;
            if (i < edge) {
                fade = i / (double) edge;
            } else if (i > count - edge) {
                fade = (count - i) / (double) edge;
            }
            double wave = Math.sin(2.0 * Math.PI * 620.0 * i / sampleRate);
            samples[i] = (short) (wave * fade * 2800);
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
            track.setVolume(0.35f);
            track.play();
            Thread.sleep(durationMs + 20);
        } catch (Exception ignored) {
        } finally {
            if (track != null) {
                track.release();
            }
        }
    }

    public static void play(boolean enabled, int tone) {
        if (!enabled) {
            return;
        }
        ToneGenerator generator = null;
        try {
            generator = new ToneGenerator(AudioManager.STREAM_MUSIC, 45);
            generator.startTone(tone, 90);
            Thread.sleep(110);
        } catch (Exception ignored) {
        } finally {
            if (generator != null) {
                generator.release();
            }
        }
    }
}
