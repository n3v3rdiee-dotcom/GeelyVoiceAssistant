package com.geely.voiceassistant.voice;

/** Wake phrase and the command that may follow it in the same utterance. */
public final class WakeTurn {
    public final boolean matched;
    public final String suffix;

    public WakeTurn(boolean matched, String suffix) {
        this.matched = matched;
        this.suffix = suffix == null ? "" : suffix;
    }

    public static WakeTurn of(String heard, String wakePhrase) {
        String wakeNorm = PhraseSplit.normalize(wakePhrase);
        String heardNorm = WakeName.canonicalize(PhraseSplit.normalize(heard), wakeNorm);
        if (!PhraseSplit.containsNormalizedPhrase(heardNorm, wakeNorm)) {
            return new WakeTurn(false, "");
        }
        String padded = " " + heardNorm + " ";
        String needle = " " + wakeNorm + " ";
        int at = padded.indexOf(needle);
        String suffix = at < 0 ? "" : padded.substring(at + needle.length()).trim();
        return new WakeTurn(true, suffix);
    }
}
