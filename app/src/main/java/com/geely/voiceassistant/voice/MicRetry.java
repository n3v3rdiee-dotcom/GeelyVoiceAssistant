package com.geely.voiceassistant.voice;

/** Limits microphone reopen attempts so a dead recorder cannot spin the capture loop. */
public final class MicRetry {
    public static final long DEFAULT_GAP_MS = 1000;

    private final long gapMs;
    private long nextAllowedMs;

    public MicRetry() {
        this(DEFAULT_GAP_MS);
    }

    public MicRetry(long gapMs) {
        this.gapMs = Math.max(0, gapMs);
    }

    public boolean allow(long nowMs) {
        return nowMs >= nextAllowedMs;
    }

    public void fail(long nowMs) {
        nextAllowedMs = nowMs + gapMs;
    }

    public void ok() {
        nextAllowedMs = 0;
    }
}
