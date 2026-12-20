package com.geely.voiceassistant;

/** Capture worker only. Never sleep on the audio path while the model is unavailable. */
final class EngineRetry {
    private long nextAttempt;
    private int delayMs = 1000;

    boolean due(long now) {
        return now >= nextAttempt;
    }

    void failed(long now) {
        nextAttempt = now + delayMs;
        delayMs = Math.min(5000, delayMs * 2);
    }

    void ready() {
        nextAttempt = 0;
        delayMs = 1000;
    }
}
