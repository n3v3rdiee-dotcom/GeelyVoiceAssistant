package com.geely.voiceassistant.speech;

import com.geely.voiceassistant.car.CarCatalog;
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
        return ACTION.matcher(text).find() || text.contains("с половиной") || text.contains("на второй уровень")
                || text.contains("на третий уровень") || text.endsWith(" скорость") || text.contains(" градуса теплее")
                || text.contains(" градуса холоднее") || text.contains("щетки вверх") || text.contains("верни щетки")
                || text.contains("дворники вверх") || text.contains("сервис дворников");
    }

    static String correct(String text) {
        String phrase = PhraseCorrect.fix(text);
        if (phrase.startsWith("открой открой ") && PROJECTION.matcher(phrase.substring(7)).matches())
            return phrase.substring(7);
        if (text.equals("выключи кондиционе") || text.equals("включи кондиционе")) return phrase;
        if (phrase.equals("открой кар плей")) return "открой карплей";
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

    // Use only complete, known vehicle phrases. The catalog also has broad substring
    // matches, which cannot establish agreement about an arbitrary spoken request.
    private static final Pattern SAFE_EQUIVALENT = Pattern.compile(
            "(?:включи|выключи) (?:кондиционер|кондер|(?:подогрев|обогрев) (?:руля|зеркал))"
            + "|(?:поставь |установи )?температур[ау] (?:на )?(?:[0-9]+|[а-я ]+)"
            + "|(?:сложи|разложи) зеркала|(?:щетки вверх|верни щетки)");

    static boolean sameVehicleAction(String a, String b) {
        if (!SAFE_EQUIVALENT.matcher(a).matches() || !SAFE_EQUIVALENT.matcher(b).matches()) return false;
        CarCatalog.Action x = CarCatalog.match(a, null), y = CarCatalog.match(b, null);
        return x != null && y != null && x.kind == CarCatalog.Kind.WRITE && y.kind == x.kind
                && x.then == null && y.then == null && x.family.equals(y.family)
                && x.property == y.property && x.area == y.area && x.intTarget == y.intTarget
                && x.floatValue == y.floatValue && x.floatTarget == y.floatTarget
                && x.adjust == y.adjust && x.preparation == y.preparation;
    }

    static boolean needsRecovery(String text) {
        return switch (text) {
            case "налицо и ноги", "на ноги", "обдух на ноги", "обдох налицо и ноги", "обдох налицом и ноги",
                    "вернее щетки", "откроем андроид авто", "откроем дроид авто", "плэй", "стопп" -> true;
            default -> false;
        };
    }

    private static boolean confirmsFragment(String first, String other) {
        return switch (first) {
            case "налицо и ноги" -> other.equals("обдув на лицо и ноги");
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
        if (first.equals("налицо и ноги") && (first.equals(other) || other.equals("лицо и ноги"))) return "обдув на лицо и ноги";
        if (confirmsFragment(first, other)) return other;
        if (protectedAction(first) && confirmsFragment(other, first)) return first;
        if (!protectedAction(first)) return first;
        if (other.isEmpty() || StopListen.matches(other)) return "";
        if (first.equals(other)) return first;
        List<String> left = PhraseSplit.checked(first);
        List<String> right = PhraseSplit.checked(other);
        if (left.isEmpty() || left.size() != right.size()) return "";
        for (int i = 0; i < left.size(); i++) {
            String a = canonical(left.get(i)), b = canonical(right.get(i));
            if (!a.equals(b) && !sameVehicleAction(a, b)) return "";
        }
        return first;
    }
}
