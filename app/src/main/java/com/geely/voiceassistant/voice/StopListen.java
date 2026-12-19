package com.geely.voiceassistant.voice;

/** Phrases that end a listening session without running a command. */
public final class StopListen {
    private static final String[] PHRASES = {
            "стоп", "хватит", "отмена", "отмени", "замолчи", "прекрати",
            "прекрати слушать", "хватит слушать", "останови слушать",
            "остановись", "стоп слушать", "закончи", "все стоп"
    };

    private StopListen() {
    }

    public static boolean matches(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        if (text.isEmpty()) {
            return false;
        }
        for (String stop : PHRASES) {
            if (text.equals(stop)) {
                return true;
            }
        }
        return false;
    }
}
