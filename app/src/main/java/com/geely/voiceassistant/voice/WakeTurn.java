package com.geely.voiceassistant.voice;

/** Wake phrase and the command that may follow it in the same utterance. */
public final class WakeTurn {
    private static final WakeTurn MISS = new WakeTurn(false, "");
    public final boolean matched;
    public final String suffix;

    public WakeTurn(boolean matched, String suffix) {
        this.matched = matched;
        this.suffix = suffix == null ? "" : suffix;
    }

    public enum Decision { WAIT, PREVIEW, CANCEL, LISTEN, COMMAND }

    /** Partial text may start feedback, but only a confirmed endpoint can dispatch a command. */
    public Decision decide(boolean endpoint, boolean previewing) {
        if (!endpoint) {
            return matched && !previewing ? Decision.PREVIEW : Decision.WAIT;
        }
        if (!matched) return previewing ? Decision.CANCEL : Decision.WAIT;
        return suffix.isEmpty() ? Decision.LISTEN : Decision.COMMAND;
    }

    public static WakeTurn of(String heard, String wakePhrase) {
        if (heard == null || heard.isEmpty()) return MISS;
        String wakeNorm = PhraseSplit.normalize(wakePhrase);
        if (wakeNorm.isEmpty()) return MISS;
        String heardNorm = WakeName.canonicalize(PhraseSplit.normalize(heard), wakeNorm);
        if (heardNorm.isEmpty()) return MISS;
        String padded = " " + heardNorm + " ";
        String needle = " " + wakeNorm + " ";
        int at = padded.indexOf(needle);
        if (at < 0) return MISS;
        String suffix = padded.substring(at + needle.length()).trim();
        return new WakeTurn(true, suffix);
    }
}
