package com.geely.voiceassistant.voice;

/** Close spellings of the wake name. The greeting still has to be present. */
final class WakeName {
    private static final String NAME = "джилли";
    private static final String[] ALIASES = {
            "джули",
            "джиль",
            "джили",
            "джулли",
            "джуль",
            "джиле",
            "джиля",
            "джилы",
            "джил",
            "джилий",
            "джилии",
            "джиллии",
            "джильи",
            "джелли",
            "джилле",
            "жилли"
    };

    private WakeName() {
    }

    static String canonicalize(String heard, String wakePhrase) {
        if (heard == null || heard.isEmpty() || !PhraseSplit.containsNormalizedPhrase(wakePhrase, NAME)) {
            return heard == null ? "" : heard;
        }
        if ("привет джилли".equals(wakePhrase) && heard.contains("привет джи")) {
            // Only join split names after the greeting, never accept a name alone.
            heard = (" " + heard + " ").replace(" привет джи ли ", " привет джилли ")
                    .replace(" привет джи лли ", " привет джилли ").trim();
        }
        if (!heard.contains("дж")) return heard;
        // Do not allocate a token array for the most frequent exact greeting.
        if (heard.equals(wakePhrase)) return heard;
        String[] words = heard.split(" ");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0) {
                out.append(' ');
            }
            out.append(alias(words[i]) ? NAME : words[i]);
        }
        return out.toString();
    }

    private static boolean alias(String word) {
        if (word.equals(NAME)) {
            return true;
        }
        for (String alias : ALIASES) {
            if (word.equals(alias)) {
                return true;
            }
        }
        if (word.length() < 4 || word.length() > 7 || !word.startsWith("дж")) {
            return false;
        }
        int lengthGap = Math.abs(word.length() - NAME.length());
        return lengthGap <= 1 && PhraseCorrect.distance(word, NAME) <= 2;
    }
}
