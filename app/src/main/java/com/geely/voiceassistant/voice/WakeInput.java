package com.geely.voiceassistant.voice;

import com.geely.voiceassistant.speech.SpeechEngine;

/** Worker-only input history. Never sends audio across calls or listening sessions. */
public final class WakeInput {
    private static final int RATE = 16000;
    private static final int MAX_STREAM = RATE * 20;
    private static final int SILENCE_PEAK = 16;
    private final PcmRing history = new PcmRing(RATE * 3 / 2);
    private int sent;
    private boolean buffered;
    private String previousText;
    private String previousWake;
    private WakeTurn previousTurn;

    /** Only reuse parsing. Every frame still gets its own endpoint and preview decision. */
    public WakeTurn match(String text, String wakePhrase) {
        if (previousTurn == null || !java.util.Objects.equals(previousText, text)
                || !java.util.Objects.equals(previousWake, wakePhrase)) {
            previousText = text;
            previousWake = wakePhrase;
            previousTurn = WakeTurn.of(text, wakePhrase);
        }
        return previousTurn;
    }

    private void clearMatch() {
        previousText = previousWake = null;
        previousTurn = null;
    }

    public boolean hasAudio() {
        return buffered;
    }

    public boolean accept(SpeechEngine engine, short[] audio, int count) {
        int peak = 0;
        for (int i = 0; sent == 0 && i < count && peak <= SILENCE_PEAK; i++)
            peak = Math.max(peak, Math.abs((int) audio[i]));
        return accept(engine, audio, count, peak);
    }

    public boolean accept(SpeechEngine engine, short[] audio, int count, int peak) {
        history.add(audio, count);
        buffered = true;
        if (sent == 0) {
            // MicCapture has already measured this exact frame, including -32768.
            if (peak <= SILENCE_PEAK) return false;
            short[] beginning = history.copy();
            engine.accept(beginning, beginning.length);
            sent = beginning.length;
        } else {
            // Trailing silence is needed for endpoint detection.
            engine.accept(audio, count);
            sent += count;
        }
        return true;
    }

    /** finishUtterance has already created a fresh native stream. */
    public void finish(boolean matched) {
        if (!matched && sent >= MAX_STREAM) {
            // A word may straddle the forced 20 s boundary. Replay the tail once.
            clearMatch();
            sent = 0;
        } else {
            clear();
        }
    }

    public void clear() {
        clearMatch();
        if (buffered) {
            history.clear();
        }
        buffered = false;
        sent = 0;
    }
}
