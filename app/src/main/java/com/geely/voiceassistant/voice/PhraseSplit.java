package com.geely.voiceassistant.voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Splits one utterance into at most five commands. */
public final class PhraseSplit {
    private static final Pattern PUNCTUATION = Pattern.compile("[^\\p{L}\\p{N}\\s]");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private static final Pattern SIGNED_VOLUME = Pattern.compile("(громкость(?:\\s+на)?\\s+)[−-]\\s*(?=\\d)");
    private static final Pattern AIRFLOW = Pattern.compile("((?:обдув|воздух) (?:на |в )?(?:лицо|ноги|стекло)) и "
                + "(?=(?:на |в )?(?:лицо|ноги|стекло)(?: |$))");
    private static final Pattern CHAIN = Pattern.compile("\\s+(?:и|потом|затем|после этого)\\s+");

    private PhraseSplit() {
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String lower = text.toLowerCase(Locale.ROOT).replace('ё', 'е');
        // Keep signed media levels invalid after punctuation removal.
        if (lower.contains("громкость")) {
            lower = SIGNED_VOLUME.matcher(lower).replaceAll("$1минус ");
        }
        return SPACES.matcher(PUNCTUATION.matcher(lower).replaceAll(" ")).replaceAll(" ").trim();
    }

    public static List<String> split(String text) {
        String normalized = normalize(text);
        List<String> commands = new ArrayList<String>();
        if (normalized.isEmpty()) {
            return commands;
        }
        // A conjunction between airflow destinations belongs to one command.
        normalized = AIRFLOW.matcher(normalized).replaceAll("$1 ");
        String[] parts = CHAIN.split(normalized);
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
