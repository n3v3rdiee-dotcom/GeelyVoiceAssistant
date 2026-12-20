package com.geely.voiceassistant.voice;

/** Worker-only monitor for a running AudioRecord that never reports an error. */
public final class MicWatchdog {
    public enum Reason { NONE, EMPTY_READS, ZERO_PCM }

    private static final long PCM_DELAY_MS = 30_000;
    private static final long EMPTY_DELAY_MS = 2_000;
    private static final long MAX_GAP_MS = 2_000;
    private long since = -1;
    private long previous = -1;
    private long samples;
    private boolean empty;
    private int backoff = 1;

    public void reset() {
        since = previous = -1;
        samples = 0;
        backoff = 1;
    }

    /** A single nonzero sample counts as signal, even if its RMS rounds down to zero. */
    public Reason observe(long now, int count, int peak, boolean eligible) {
        if (count < 0 || (count > 0 && peak != 0)) {
            reset();
            return Reason.NONE;
        }
        if (!eligible) {
            since = previous = -1;
            return Reason.NONE;
        }
        boolean noData = count == 0;
        // Do not count time spent asleep, handling a command or waiting for audio focus.
        if (since < 0 || now < previous || now - previous > MAX_GAP_MS || noData != empty) {
            since = now;
            samples = 0;
            empty = noData;
        }
        previous = now;
        samples += count;
        long delay = (empty ? EMPTY_DELAY_MS : PCM_DELAY_MS) * backoff;
        if (now - since < delay || (!empty && samples < 16L * delay)) return Reason.NONE;
        since = previous = -1;
        // Keep probing long stalls, but avoid a restart loop on digitally gated inputs.
        backoff = Math.min(4, backoff * 2);
        return empty ? Reason.EMPTY_READS : Reason.ZERO_PCM;
    }
}
