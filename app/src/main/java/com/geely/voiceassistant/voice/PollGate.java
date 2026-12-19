package com.geely.voiceassistant.voice;

/** Lets a poll run at most once per interval. */
public final class PollGate {
    private final long gapMs;
    private long nextMs;

    public PollGate(long gapMs) {
        this.gapMs = Math.max(0, gapMs);
    }

    public boolean due(long nowMs) {
        if (nowMs < nextMs) {
            return false;
        }
        nextMs = nowMs + gapMs;
        return true;
    }
}
