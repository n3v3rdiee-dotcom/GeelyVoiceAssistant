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
    private int measured;
    private int valid, peak;
    private final boolean[] quiet = new boolean[levels.length];

    // Lazy per-turn cache. Partial frames stay in samples until a full block exists.
    private void measure() {
        for (; measured < size / BLOCK; measured++) {
            int n = measured;
            long energy = 0;
            int saturated = 0;
            for (int i = n * BLOCK; i < (n + 1) * BLOCK; i++) {
                int v = samples[i];
                energy += (long)v * v;
                if (Math.abs(v) >= 32760) saturated++;
            }
            quiet[n] = energy <= BLOCK * 50L * 50;
            int rms = saturated >= BLOCK / 8 ? -1 : (int)Math.sqrt(energy / (double)BLOCK);
            levels[n] = rms;
            if (rms >= 0) {
                histogram[Math.min(255, rms / 8)]++;
                peak = Math.max(peak, rms);
                valid++;
            }
        }
    }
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
        if (measured != 0) Arrays.fill(histogram, 0);
        size = measured = peak = valid = 0;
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
        boolean completeQuery = partial.endsWith("какая температура") || partial.equals("обдув на ноги");
        if (!media && !control && !completeQuery) return false;
        measure();
        // With a partial trailing block require one more measured block, and verify the remainder.
        int tail = size % BLOCK;
        for (int n = measured - 40; n < measured; n++) if (!quiet[n]) return false;
        long energy = 0;
        for (int i = size - tail; i < size; i++) energy += (long)samples[i] * samples[i];
        return energy <= tail * 50L * 50;
    }

    boolean complete(String partial) {
        if (overflow || partial == null || partial.isEmpty()) return true;
        int last = partial.lastIndexOf(' ');
        String word = partial.substring(last + 1);
        if (!(word.equals("включи") || word.equals("выключи") || word.equals("отключи")
                || word.equals("открой") || word.equals("закрой") || word.equals("подними")
                || word.equals("опусти") || word.equals("сложи") || word.equals("разложи")
                || word.equals("подогрев") || word.equals("обогрев") || word.equals("вентиляцию") || partial.endsWith("обдув на")
                || word.equals("затем") || word.equals("потом") || word.equals("и"))) {
            return true;
        }
        if (graceStart < 0) graceStart = size;
        return size - graceStart >= 4800;
    }

    // Estimate the low energy quintile across this utterance, not just the first frame.
    // Ignore saturated pops. Two adjacent blocks must exceed the background.
    float[] window() {
        return window(PRE_ROLL);
    }

    private float[] window(int preRoll) {
        if (overflow) return null;
        measure();
        int blocks = measured;
        int floor = 0, remaining = valid / 5;
        while (floor < 255 && (remaining -= histogram[floor]) >= 0) floor++;
        // On quiet, high signal-to-noise clips use a 6 dB boost for verification only.
        float gain = verificationGain(peak, floor);
        int threshold = Math.max(peak < 192 && floor < 3 ? 30 : 60, floor * 20);
        int onset = -1, last = -1;
        for (int n = 1; n < blocks; n++) {
            if (levels[n-1] <= threshold || levels[n] <= threshold) continue;
            if (onset < 0) onset = (n - 1) * BLOCK;
            last = (n + 1) * BLOCK;
        }
        if (onset < 0 || last - onset > 8 * RATE) return null;
        int start = Math.max(0, onset - preRoll);
        int end = Math.min(size, last + RATE / 3);
        float[] out = new float[last - onset + preRoll + RATE * 6 / 5];
        for (int i = start; i < end; i++) {
            out[i - onset + preRoll] = Math.max(-1f, Math.min(1f, samples[i] * gain / 32768f));
        }
        return out;
    }

    // Apply one bounded gain to the verification copy, never to live audio.
    static float verificationGain(int peak, int floor) {
        if (peak <= 0 || floor >= 3 || peak >= 384) return 1f;
        return Math.min(2f, 384f / peak);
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
        if (input.isEmpty() || PhraseSplit.checked(input).isEmpty())
            return reject(SpeechEngine.Rejection.UNVERIFIED);
        String result = CommandAgreement.correct(input);
        boolean mandatory = CommandAgreement.protectedAction(result);
        if (mandatory || CommandAgreement.needsRecovery(result)) {
            // A short initial consonant is sensitive to decoder alignment.
            int context = result.equals("щетки вверх") ? PRE_ROLL + RATE / 10 : PRE_ROLL;
            if (result.equals("налицо и ноги")) context = 1200;
            float[] audio = window(context);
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
