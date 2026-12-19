package com.geely.voiceassistant.voice;

/** Sample shape of one PCM buffer. Speech text is not stored here. */
public final class PcmStats {
    public final int min;
    public final int max;
    public final int mean;
    public final int clipped;
    public final int zeroCross;

    public PcmStats(int min, int max, int mean, int clipped, int zeroCross) {
        this.min = min;
        this.max = max;
        this.mean = mean;
        this.clipped = clipped;
        this.zeroCross = zeroCross;
    }

    public static PcmStats of(short[] pcm, int count) {
        if (pcm == null || count <= 0) {
            return new PcmStats(0, 0, 0, 0, 0);
        }
        int limit = Math.min(count, pcm.length);
        int min = pcm[0];
        int max = pcm[0];
        long sum = 0;
        int clipped = 0;
        int zeroCross = 0;
        int previous = pcm[0];
        for (int i = 0; i < limit; i++) {
            int sample = pcm[i];
            if (sample < min) {
                min = sample;
            }
            if (sample > max) {
                max = sample;
            }
            if (sample >= 32767 || sample <= -32768) {
                clipped++;
            }
            if (i > 0 && ((previous >= 0 && sample < 0) || (previous < 0 && sample >= 0))) {
                zeroCross++;
            }
            previous = sample;
            sum += sample;
        }
        return new PcmStats(min, max, (int) (sum / limit), clipped, zeroCross);
    }
}
