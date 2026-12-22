package com.geely.voiceassistant.speech;

/** Debug only. Aggregate timing and counts, no audio or text. */
public final class DecodeStats {
    private DecodeStats() {}
    private static long samples, elapsed, frames, maxFrame, lastFinish, retries, conflicts;

    static synchronized void reset() {
        samples = elapsed = frames = maxFrame = lastFinish = retries = conflicts = 0;
    }

    static synchronized void frame(int count, long nanos) {
        samples += count;
        elapsed += nanos;
        maxFrame = Math.max(maxFrame, nanos);
        frames++;
    }

    static synchronized void finish(long nanos, boolean retried, SpeechEngine.Rejection rejection) {
        elapsed += nanos;
        lastFinish = nanos;
        if (retried) retries++;
        if (rejection == SpeechEngine.Rejection.CONFLICT) conflicts++;
    }

    public static synchronized String summary() {
        if (frames == 0) return "";
        double rtf = Math.round(elapsed * 0.016 / samples) / 1000.0;
        return "\nSherpa greedy · RTF " + rtf + " · максимум блока " + maxFrame / 1000000 + " мс"
                + "\nЗавершение " + lastFinish / 1000000 + " мс · перепроверки " + retries
                + " · конфликты " + conflicts;
    }
}
