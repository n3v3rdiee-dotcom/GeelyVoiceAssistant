package com.geely.voiceassistant.car;

/** Holds a failed ECarX probe and allows the next try only after the retry interval. */
public final class ProbeRetry {
    public static final long DEFAULT_GAP_MS = 15000;

    private final long gapMs;
    private boolean failed;
    private long nextAllowedMs;

    public ProbeRetry() {
        this(DEFAULT_GAP_MS);
    }

    public ProbeRetry(long gapMs) {
        this.gapMs = Math.max(0, gapMs);
    }

    public boolean allow(long nowMs) {
        return !failed || nowMs >= nextAllowedMs;
    }

    public void fail(long nowMs) {
        failed = true;
        nextAllowedMs = nowMs + gapMs;
    }

    public void ok() {
        failed = false;
        nextAllowedMs = 0;
    }
}
