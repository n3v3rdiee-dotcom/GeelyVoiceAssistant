package com.geely.voiceassistant.speech;

/** Debug only. Aggregate timing and counts, no audio or text. */
public final class DecodeStats {
    private DecodeStats() {}
    private static long samples, elapsed, frames, maxFrame, lastFinish, retries, conflicts;

    private static final long[] finishes = new long[128];
    private static int recorded;
    private static long lastVerification;

    static synchronized void verification(long nanos) { lastVerification = nanos; }

    static synchronized void reset() {
        recorded = 0;
        lastVerification = 0;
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
        finishes[recorded++ % finishes.length] = nanos;
        lastFinish = nanos;
        if (retried) retries++;
        if (rejection == SpeechEngine.Rejection.CONFLICT) conflicts++;
    }

    public static synchronized String summary() {
        if (frames == 0) return "";
        double rtf = Math.round(elapsed * 0.016 / samples) / 1000.0;
        int count = Math.min(recorded, finishes.length);
        long[] sorted = java.util.Arrays.copyOf(finishes, count);
        java.util.Arrays.sort(sorted);
        String latency = count == 0 ? "" : "\nИтог p50/p95/max " + sorted[(count-1)/2] / 1000000
                + "/" + sorted[(count*95-1)/100] / 1000000 + "/" + sorted[count-1] / 1000000
                + " мс · проверка " + lastVerification / 1000000 + " мс";
        return latency + "\nSherpa greedy · RTF " + rtf + " · максимум блока " + maxFrame / 1000000 + " мс"
                + "\nЗавершение " + lastFinish / 1000000 + " мс · перепроверки " + retries
                + " · конфликты " + conflicts;
    }
}
