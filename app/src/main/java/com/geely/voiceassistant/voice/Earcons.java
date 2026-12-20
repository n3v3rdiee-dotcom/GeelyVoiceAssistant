package com.geely.voiceassistant.voice;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;
import com.geely.voiceassistant.store.SettingsStore;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class Earcons {
    private Earcons() {
    }

    // 25% preserves the original peak of 2800 * 0.35. Only this track changes.
    static int peak(int percent) {
        int level = Math.max(1, Math.min(100, percent));
        return Math.round(15680f * level * level / 10000f);
    }

    static final int RATE = 16000;

    // Never mix cues or accumulate a backlog when the driver tries several sounds.
    private static final ThreadPoolExecutor PLAYER = new ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), task -> new Thread(task, "gva-earcon"),
            new ThreadPoolExecutor.DiscardOldestPolicy());

    static {
        PLAYER.allowCoreThreadTimeOut(true);
    }

    // Accessed only by PLAYER. Keep at most one PCM buffer per cue (under 17 KiB total).
    private static final java.util.EnumMap<SettingsStore.Cue, CueSamples> CACHE =
            new java.util.EnumMap<>(SettingsStore.Cue.class);

    static final class CueSamples {
        private int tone;
        private int volume;
        private short[] pcm;

        short[] get(int selected, int percent) {
            if (pcm == null || tone != selected || volume != percent) {
                pcm = render(selected, percent);
                tone = selected;
                volume = percent;
            }
            return pcm;
        }
    }

    public static void playCue(SettingsStore settings, SettingsStore.Cue cue, boolean preview) {
        if (!preview && !settings.cueEnabled(cue)) return;
        int tone = settings.cueTone(cue);
        int volume = settings.cueVolume(cue);
        int gain = settings.soundGain();
        if (gain > 0) PLAYER.execute(() -> {
            CueSamples samples = CACHE.computeIfAbsent(cue, key -> new CueSamples());
            play(samples.get(tone, volume), gain);
        });
    }

    // Short attacks and tapered tails avoid clicks. Time is measured in seconds.
    private static double note(double t, double hz, double decay) {
        if (t < 0) return 0;
        return Math.min(1, t / 0.006) * Math.exp(-decay * t) * Math.sin(2 * Math.PI * hz * t);
    }

    static short[] render(int tone, int percent) {
        int durationMs = switch (tone) {
            case 1 -> 126;
            case 2 -> 172;
            case 3 -> 104;
            case 4 -> 156;
            case 5 -> 70;
            default -> 140;
        };
        int count = RATE * durationMs / 1000;
        short[] samples = new short[count];
        int amplitude = peak(percent);
        for (int i = 0; i < count; i++) {
            double t = i / (double) RATE;
            double tail = Math.min(1, (count - 1 - i) / (RATE * (tone == 5 ? 0.012 : 0.028)));
            double wave = switch (tone) {
                case 1 -> 0.81 * note(t, 392, 13) + 0.19 * note(t, 1568, 49);
                case 2 -> 0.73 * note(t, 659.25, 16) + 0.75 * note(t - 0.071, 987.77, 12);
                case 3 -> Math.min(1, t / 0.007) * Math.exp(-7 * t)
                        * Math.sin(2 * Math.PI * (460 * t + 17 * (1 - Math.exp(-38 * t))));
                case 4 -> 0.46 * note(t, 523.25, 7) + 0.32 * note(t, 659.25, 8)
                        + 0.22 * note(t, 783.99, 9);
                case 5 -> Math.min(1, t / 0.012) * Math.sin(2 * Math.PI * 620 * t);
                default -> 0.79 * note(t, 880, 10) + 0.21 * note(t, 1763, 23);
            };
            samples[i] = (short) Math.round(wave * tail * amplitude);
        }
        return samples;
    }

    private static void play(short[] samples, int gain) {
        AudioTrack track = null;
        try {
            int bytes = samples.length * 2;
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(bytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
            if (track.write(samples, 0, samples.length) != samples.length) {
                Log.w("GvaEarcon", "Incomplete cue write");
                return;
            }
            if (gain != 100) track.setVolume(gain / 100f);
            track.play();
            int durationMs = samples.length * 1000 / RATE;
            Thread.sleep(durationMs);
            for (int i = 0; i < 15 && track.getPlaybackHeadPosition() < samples.length; i++) {
                Thread.sleep(10);
            }
            Thread.sleep(20);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failure) {
            Log.w("GvaEarcon", "Cannot play cue", failure);
        } finally {
            if (track != null) {
                track.release();
            }
        }
    }
}
