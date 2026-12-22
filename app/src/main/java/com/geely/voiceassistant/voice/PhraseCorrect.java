package com.geely.voiceassistant.voice;

/** Only reviewed transcription errors may change a command. */
public final class PhraseCorrect {
    private static final String[][] REPLACEMENTS = {
            {"кандиционер", "кондиционер"},
            {"кондицыонер", "кондиционер"},
            {"кондиционерр", "кондиционер"},
            {"кандер", "кондер"},
            {"винтилятор", "вентилятор"},
            {"вентелятор", "вентилятор"},
            {"падагрев", "подогрев"},
            {"падагрей", "подогрей"},
            {"абагрев", "обогрев"},
            {"абагрей", "обогрей"},
            {"лабового", "лобового"},
            {"лабовое", "лобовое"},
            {"лабавое", "лобовое"},
            {"лобавого", "лобового"},
            {"лобавое", "лобовое"},
            {"сидение", "сиденье"},
            {"сидения", "сиденья"},
            {"рециркуляцыя", "рециркуляция"},
            {"багажникь", "багажник"},
            {"кондиционе", "кондиционер"},
            {"открои", "открой"}
    };

    private PhraseCorrect() {
    }

    public static String fix(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        // Folding controls the pair. Never broaden an explicit side or a search query.
        return switch (text) {
            case "сложи зеркало", "сложить зеркало", "сложить зеркала" -> "сложи зеркала";
            case "разложи зеркало", "разложить зеркало", "разложить зеркала" -> "разложи зеркала";
            default -> replaceKnown(text);
        };
    }

    private static String replaceKnown(String text) {
        String[] words = text.split(" ");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            for (String[] pair : REPLACEMENTS) {
                if (word.equals(pair[0])) {
                    word = pair[1];
                    break;
                }
            }
            if (i > 0) {
                out.append(' ');
            }
            out.append(word);
        }
        return out.toString();
    }

    public static int distance(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }
}
