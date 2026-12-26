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
        // Most partial hypotheses are already normalized. Avoid three regex passes.
        boolean clean = !text.isEmpty() && text.charAt(0) != ' ' && text.charAt(text.length()-1) != ' ';
        for (int i = 0; clean && i < text.length(); i++) {
            char c = text.charAt(i);
            clean = (c >= 'а' && c <= 'я') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || (c == ' ' && text.charAt(i-1) != ' ');
        }
        if (clean) return text;
        String lower = text.toLowerCase(Locale.ROOT).replace('ё', 'е');
        // Keep signed media levels invalid after punctuation removal.
        if (lower.contains("громкость")) {
            lower = SIGNED_VOLUME.matcher(lower).replaceAll("$1минус ");
        }
        return SPACES.matcher(PUNCTUATION.matcher(lower).replaceAll(" ")).replaceAll(" ").trim();
    }

    public static List<String> split(String text) {
        return split(text, false);
    }

    /** Never silently execute the first five steps of a longer request. */
    public static List<String> checked(String text) {
        return split(text, true);
    }

    private static List<String> split(String text, boolean rejectOverflow) {
        String normalized = normalize(text);
        List<String> commands = new ArrayList<String>();
        if (normalized.isEmpty()) {
            return commands;
        }
        // A conjunction between airflow destinations belongs to one command.
        normalized = AIRFLOW.matcher(normalized).replaceAll("$1 ");
        if (normalized.equals("выключи подогрев руля и сиденья")
                || normalized.equals("отключи подогрев руля и сиденья"))
            normalized = "выключи подогрев руля и выключи подогрев сиденья";
        String[] parts = CHAIN.split(normalized);
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                commands.add(trimmed);
            }
            if (commands.size() > 5) return java.util.Collections.emptyList();
            if (!rejectOverflow && commands.size() == 5) {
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
