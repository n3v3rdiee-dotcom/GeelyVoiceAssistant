package com.geely.voiceassistant.speech;

import com.geely.voiceassistant.voice.PhraseSplit;
import com.geely.voiceassistant.voice.StopListen;
import com.geely.voiceassistant.voice.WakeTurn;
import java.util.Arrays;
import java.util.function.Function;

/** Worker-owned history. Keep the entire turn, including any leading negation. */
final class SpeechReview {
    static final int RATE = 16000, BLOCK = 320, PRE_ROLL = 3200;
    // Maximum listen timeout (20 s) plus wake history and one capture frame.
    private final short[] samples = new short[22 * RATE];
    private final int[] levels = new int[samples.length / BLOCK];
    private final int[] histogram = new int[256];
    private int size;
    private boolean overflow;
    private int graceStart = -1;
    boolean retried;
    SpeechEngine.Rejection rejection = SpeechEngine.Rejection.NONE;

    void add(short[] pcm, int count) {
        if (count > samples.length - size) overflow = true;
        if (overflow) return;
        System.arraycopy(pcm, 0, samples, size, count);
        size += count;
    }

    void reset() {
        Arrays.fill(samples, 0, size, (short) 0);
        size = 0;
        overflow = retried = false;
        rejection = SpeechEngine.Rejection.NONE;
        graceStart = -1;
    }

    // Only before the first word. Preserve quiet attacks and the combined wake prefix.
    static boolean silent(short[] pcm, int count) {
        int peak = 0;
        for (int i = 0; i < count; i++) {
            peak = Math.max(peak, Math.abs((int)pcm[i]));
            if (peak > 64) return false;
        }
        if (peak <= 16) return true;
        if (count != 5 * BLOCK) return false;
        long min = Long.MAX_VALUE, max = 0;
        for (int i = 0; i < count; i += BLOCK) {
            long energy = 0;
            for (int k = i; k < i + BLOCK; k++) energy += (long)pcm[k] * pcm[k];
            min = Math.min(min, energy);
            max = Math.max(max, energy);
        }
        return max <= BLOCK * 40L * 40 && min * 2 > max;
    }

    // End the turn before the decoder consumes the first syllable of the next request.
    // Require 800 ms of measured quiet. Bare verbs and greetings still wait for the decoder.
    boolean shortPause(String partial) {
        if (overflow || size < RATE || partial.isEmpty()) return false;
        boolean media = partial.equals("плей") || partial.equals("пауза") || partial.equals("громче")
                || partial.equals("тише") || partial.equals("стоп");
        boolean control = partial.startsWith("включи ") || partial.startsWith("выключи ")
                || partial.startsWith("отключи ");
        if (!media && !control) return false;
        for (int i = size - BLOCK; i >= size - 40 * BLOCK; i -= BLOCK) {
            long energy = 0;
            for (int k = i; k < i + BLOCK; k++) energy += (long)samples[k] * samples[k];
            if (energy > BLOCK * 50L * 50) return false;
        }
        return true;
    }

    boolean complete(String partial) {
        if (overflow || partial == null || partial.isEmpty()) return true;
        int last = partial.lastIndexOf(' ');
        String word = partial.substring(last + 1);
        if (!(word.equals("включи") || word.equals("выключи") || word.equals("отключи")
                || word.equals("открой") || word.equals("закрой") || word.equals("подними")
                || word.equals("опусти") || partial.endsWith("обдув на")
                || word.equals("затем") || word.equals("потом") || word.equals("и"))) {
            return true;
        }
        if (graceStart < 0) graceStart = size;
        return size - graceStart >= 4800;
    }

    // Estimate the low energy quintile across this utterance, not just the first frame.
    // Ignore saturated pops. Two adjacent blocks must exceed the background.
    float[] window() {
        if (overflow) return null;
        Arrays.fill(histogram, 0);
        int blocks = size / BLOCK;
        int valid = 0, peak = 0;
        for (int n = 0; n < blocks; n++) {
            long energy = 0;
            int saturated = 0;
            for (int k = n * BLOCK; k < (n + 1) * BLOCK; k++) {
                int value = samples[k];
                energy += (long)value * value;
                if (Math.abs(value) >= 32760) saturated++;
            }
            levels[n] = saturated >= BLOCK / 8 ? -1 : (int)Math.sqrt(energy / (double)BLOCK);
            if (levels[n] >= 0) {
                histogram[Math.min(255, levels[n] / 8)]++;
                peak = Math.max(peak, levels[n]);
                valid++;
            }
        }
        int floor = 0, remaining = valid / 5;
        while (floor < 255 && (remaining -= histogram[floor]) >= 0) floor++;
        // On quiet, high signal-to-noise clips use a 6 dB boost for verification only.
        int gain = peak < 192 && floor < 3 ? 2 : 1;
        int threshold = Math.max(60 / gain, floor * 20);
        int onset = -1, last = -1;
        for (int n = 1; n < blocks; n++) {
            if (levels[n-1] <= threshold || levels[n] <= threshold) continue;
            if (onset < 0) onset = (n - 1) * BLOCK;
            last = (n + 1) * BLOCK;
        }
        if (onset < 0 || last - onset > 8 * RATE) return null;
        int start = Math.max(0, onset - PRE_ROLL);
        int end = Math.min(size, last + RATE / 3);
        float[] out = new float[last - onset + PRE_ROLL + RATE * 6 / 5];
        for (int i = start; i < end; i++) {
            out[i - onset + PRE_ROLL] = Math.max(-1f, Math.min(1f, samples[i] * gain / 32768f));
        }
        return out;
    }

    private String reject(SpeechEngine.Rejection reason) {
        rejection = reason;
        return "";
    }

    String finish(String raw, String wake, Function<float[], String> decode) {
        if (raw.isEmpty()) return raw;
        WakeTurn turn = wake == null ? null : WakeTurn.of(raw, wake);
        if (turn != null && (!turn.matched || turn.suffix.isEmpty())) return raw;
        String input = PhraseSplit.normalize(turn == null ? raw : turn.suffix);
        if (turn != null && WakeTurn.of(input, wake).matched) return reject(SpeechEngine.Rejection.CONFLICT);
        if (StopListen.matches(input) || CommandAgreement.literal(input)) return raw;
        if (CommandAgreement.cancelled(input)) return reject(SpeechEngine.Rejection.CANCELLED);
        if (CommandAgreement.ambiguous(input)) return reject(SpeechEngine.Rejection.UNVERIFIED);
        String result = CommandAgreement.correct(input);
        boolean mandatory = CommandAgreement.protectedAction(result);
        if (mandatory || CommandAgreement.needsRecovery(result)) {
            float[] audio = window();
            if (audio == null) return mandatory ? reject(SpeechEngine.Rejection.UNVERIFIED) : raw;
            retried = true;
            String other = PhraseSplit.normalize(decode.apply(audio));
            if (turn != null) {
                WakeTurn again = WakeTurn.of(other, wake);
                if (again.matched) other = again.suffix;
            }
            result = CommandAgreement.decide(result, CommandAgreement.correct(other));
            if (result.isEmpty()) return reject(other.isEmpty()
                    ? SpeechEngine.Rejection.UNVERIFIED : SpeechEngine.Rejection.CONFLICT);
        }
        if (result.equals(input)) return raw;
        return turn == null ? result : wake + " " + result;
    }
}
