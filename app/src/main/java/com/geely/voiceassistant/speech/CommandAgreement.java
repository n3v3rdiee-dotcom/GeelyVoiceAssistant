package com.geely.voiceassistant.speech;

import com.geely.voiceassistant.voice.PhraseCorrect;
import com.geely.voiceassistant.voice.PhraseSplit;
import com.geely.voiceassistant.voice.StopListen;
import java.util.List;
import java.util.regex.Pattern;

/** Compares complete commands. Never resolves a disagreement by selecting the more plausible action. */
final class CommandAgreement {
    private CommandAgreement() {}

    private static final Pattern ACTION = Pattern.compile(
            "(?:^| )(?:включи|включить|выключи|выключить|отключи|отключить|приоткрой|открой|открыть|"
            + "закрой|закрыть|подними|поднять|опусти|опустить|сложи|сложить|разложи|разложить)(?= |$)");
    private static final Pattern CANCEL = Pattern.compile(
            "(?:^| )(?:не|нет|нельзя|отмени|отмена|передумал[а]?|запрещаю|перестань|не надо|либо|или|стоп)(?= |$)");
    private static final Pattern PROJECTION = Pattern.compile("открой (?:карплей|андроид авто)");
    private static final Pattern STEERING = Pattern.compile(
            "((?:включи|выключи) (?:подогрев|обогрев)) (?:жуля|жиля|руле|рулем)");

    static boolean literal(String input) {
        return (input.startsWith("найди ") || input.startsWith("поищи "))
                && PhraseSplit.split(input).size() == 1;
    }

    static boolean cancelled(String text) {
        return CANCEL.matcher(text).find();
    }

    private static final Pattern AMBIGUOUS_VERB = Pattern.compile(
            "(?:^| )(?:выключу|отключу|включу|выключай|отключай|включай)(?= |$)");

    static boolean ambiguous(String text) {
        return AMBIGUOUS_VERB.matcher(text).find();
    }

    static boolean protectedAction(String text) {
        return ACTION.matcher(text).find() || text.contains("щетки вверх") || text.contains("верни щетки")
                || text.contains("дворники вверх") || text.contains("сервис дворников");
    }

    static String correct(String text) {
        String phrase = PhraseCorrect.fix(text);
        if (phrase.startsWith("открой открой ") && PROJECTION.matcher(phrase.substring(7)).matches())
            return phrase.substring(7);
        if (phrase.equals("четки вверх")) return "щетки вверх";
        if (phrase.equals("вернищетки") || phrase.equals("верни четки")) return "верни щетки";
        if (phrase.equals("обдув на лицом и ноги") || phrase.equals("обдув налицо и ноги")) return "обдув на лицо и ноги";
        var match = STEERING.matcher(phrase);
        return match.matches() ? match.group(1) + " руля" : text;
    }

    private static String canonical(String part) {
        if (part.equals("дворники вверх") || part.equals("сервис дворников")) return "щетки вверх";
        String[] words = PhraseCorrect.fix(correct(part)).split(" ");
        for (int i = 0; i < words.length; i++) {
            words[i] = switch (words[i]) {
                case "отключить", "отключи", "выключить" -> "выключи";
                case "включить" -> "включи";
                case "открыть" -> "открой";
                case "закрыть" -> "закрой";
                case "поднять" -> "подними";
                case "опустить" -> "опусти";
                case "плэй" -> "плей";
                default -> words[i];
            };
        }
        return String.join(" ", words);
    }

    static boolean needsRecovery(String text) {
        return switch (text) {
            case "на ноги", "обдух на ноги", "обдох налицо и ноги", "обдох налицом и ноги",
                    "вернее щетки", "откроем андроид авто", "откроем дроид авто", "плэй", "стопп" -> true;
            default -> false;
        };
    }

    private static boolean confirmsFragment(String first, String other) {
        return switch (first) {
            case "на ноги", "обдух на ноги" -> other.equals("обдув на ноги");
            case "обдох налицо и ноги", "обдох налицом и ноги" -> other.equals("обдув на лицо и ноги");
            case "вернее щетки" -> other.equals("верни щетки");
            case "откроем андроид авто", "откроем дроид авто" -> other.equals("открой андроид авто");
            case "плэй" -> other.equals("плей");
            default -> false;
        };
    }

    static String decide(String first, String other) {
        if (first.equals("стопп") && other.equals("стоп")) return "стоп";
        if (cancelled(first) || cancelled(other)) return "";
        if (confirmsFragment(first, other)) return other;
        if (protectedAction(first) && confirmsFragment(other, first)) return first;
        if (!protectedAction(first)) return first;
        if (other.isEmpty() || StopListen.matches(other)) return "";
        if (first.equals(other)) return first;
        List<String> left = PhraseSplit.split(first);
        List<String> right = PhraseSplit.split(other);
        if (left.size() != right.size()) return "";
        for (int i = 0; i < left.size(); i++) {
            if (!canonical(left.get(i)).equals(canonical(right.get(i)))) return "";
        }
        return first;
    }
}
