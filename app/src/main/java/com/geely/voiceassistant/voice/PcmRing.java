package com.geely.voiceassistant.voice;

/** Bounded mono PCM history for stream handoff or debug capture. */
public final class PcmRing {
    private final short[] data;
    private int next;
    private int filled;

    public PcmRing(int samples) {
        data = new short[Math.max(1, samples)];
    }

    public synchronized void add(short[] pcm, int count) {
        if (pcm == null || count <= 0) {
            return;
        }
        int limit = Math.min(count, pcm.length);
        for (int i = 0; i < limit; i++) {
            data[next] = pcm[i];
            next = (next + 1) % data.length;
            if (filled < data.length) {
                filled++;
            }
        }
    }

    public synchronized void clear() {
        java.util.Arrays.fill(data, (short) 0);
        filled = 0;
        next = 0;
    }

    public synchronized short[] copy() {
        short[] out = new short[filled];
        int start = filled < data.length ? 0 : next;
        for (int i = 0; i < filled; i++) {
            out[i] = data[(start + i) % data.length];
        }
        return out;
    }
}
