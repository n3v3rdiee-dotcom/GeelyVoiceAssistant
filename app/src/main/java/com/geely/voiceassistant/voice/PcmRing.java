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
        if (limit >= data.length) {
            // This read replaces the entire history, including any older wrapped tail.
            System.arraycopy(pcm, limit - data.length, data, 0, data.length);
            next = 0;
            filled = data.length;
            return;
        }
        int first = Math.min(limit, data.length - next);
        System.arraycopy(pcm, 0, data, next, first);
        if (first < limit) System.arraycopy(pcm, first, data, 0, limit - first);
        next = (next + limit) % data.length;
        filled = Math.min(data.length, filled + limit);
    }

    public synchronized void clear() {
        java.util.Arrays.fill(data, (short) 0);
        filled = 0;
        next = 0;
    }

    public synchronized short[] copy() {
        short[] out = new short[filled];
        int start = filled < data.length ? 0 : next;
        int first = Math.min(filled, data.length - start);
        System.arraycopy(data, start, out, 0, first);
        if (first < filled) System.arraycopy(data, 0, out, first, filled - first);
        return out;
    }
}
