package com.geely.voiceassistant.voice;

import java.util.HashSet;
import java.util.List;

/** Maps a close transcript onto a known command. The speech engine stays the same. */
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
            {"багажникь", "багажник"}
    };

    private PhraseCorrect() {
    }

    public static String fix(String phrase, List<String> vocabulary) {
        String text = PhraseSplit.normalize(phrase);
        if (text.isEmpty()) {
            return text;
        }
        String replaced = replaceKnown(text);
        if (vocabulary == null || vocabulary.isEmpty() || exact(replaced, vocabulary)) {
            return replaced;
        }
        String near = nearest(replaced, vocabulary);
        return near == null ? replaced : near;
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

    private static boolean exact(String text, List<String> vocabulary) {
        for (String entry : vocabulary) {
            if (text.equals(PhraseSplit.normalize(entry))) {
                return true;
            }
        }
        return false;
    }

    private static String nearest(String text, List<String> vocabulary) {
        String best = null;
        int bestDistance = Integer.MAX_VALUE;
        int ties = 0;
        HashSet<String> seen = new HashSet<String>();
        for (String entry : vocabulary) {
            String candidate = PhraseSplit.normalize(entry);
            if (candidate.isEmpty() || !seen.add(candidate)) {
                continue;
            }
            int distance = distance(text, candidate);
            int limit = candidate.length() <= 8 ? 1 : 2;
            if (distance == 0 || distance > limit || digitsDiffer(text, candidate)) {
                continue;
            }
            if (distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
                ties = 1;
            } else if (distance == bestDistance) {
                ties++;
            }
        }
        return ties == 1 ? best : null;
    }

    private static boolean digitsDiffer(String left, String right) {
        return !digits(left).equals(digits(right)) && !digits(left).isEmpty() && !digits(right).isEmpty();
    }

    private static String digits(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char symbol = text.charAt(i);
            if (symbol >= '0' && symbol <= '9') {
                out.append(symbol);
            }
        }
        return out.toString();
    }

    static int distance(String left, String right) {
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
