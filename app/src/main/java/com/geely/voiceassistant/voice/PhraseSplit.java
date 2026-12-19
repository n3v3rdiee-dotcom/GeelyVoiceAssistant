package com.geely.voiceassistant.voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Splits one utterance into at most five commands. */
public final class PhraseSplit {
    private PhraseSplit() {
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.toLowerCase(Locale.ROOT)
                .replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public static List<String> split(String text) {
        String normalized = normalize(text);
        List<String> commands = new ArrayList<String>();
        if (normalized.isEmpty()) {
            return commands;
        }
        String[] parts = normalized.split("\\s+(?:и|потом|затем|после этого)\\s+");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                commands.add(trimmed);
            }
            if (commands.size() == 5) {
                break;
            }
        }
        return commands;
    }

    public static boolean containsPhrase(String haystack, String needle) {
        return containsNormalizedPhrase(normalize(haystack), normalize(needle));
    }

    /** Matches a normalized phrase only on word boundaries. */
    public static boolean containsNormalizedPhrase(String haystack, String needle) {
        if (haystack == null || needle == null || needle.isEmpty() || haystack.isEmpty()) {
            return false;
        }
        return (" " + haystack + " ").contains(" " + needle + " ");
    }
}
