package com.geely.voiceassistant.voice;

/** Independent 0.7-beta reference for the single-pass PCM implementation. */
final class MicLevel {
    public final int peak;
    public final int rms;
    public final boolean zero;

    public MicLevel(int peak, int rms, boolean zero) {
        this.peak = peak;
        this.rms = rms;
        this.zero = zero;
    }

    public static MicLevel of(short[] pcm, int count) {
        if (pcm == null || count <= 0) {
            return new MicLevel(0, 0, true);
        }
        int limit = Math.min(count, pcm.length);
        int peak = 0;
        long sum = 0;
        boolean zero = true;
        for (int i = 0; i < limit; i++) {
            int sample = pcm[i];
            int abs = sample == Short.MIN_VALUE ? 32768 : Math.abs(sample);
            if (abs > peak) {
                peak = abs;
            }
            if (sample != 0) {
                zero = false;
            }
            sum += (long) sample * sample;
        }
        int rms = (int) Math.round(Math.sqrt(sum / (double) limit));
        return new MicLevel(peak, rms, zero);
    }
}
