package com.geely.voiceassistant.car;

import com.geely.voiceassistant.voice.PhraseSplit;

/** Alternate car wordings for commands this app already performs. */
final class CarSynonyms {
    private CarSynonyms() {
    }

    static String apply(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        if (text.isEmpty()) {
            return text;
        }
        text = text.replace("теплей", "теплее").replace("холодней", "холоднее");
        if (text.equals("мягкий") || text.equals("обдув мягкий")) {
            return "обдув мягкий";
        }
        if (text.equals("умеренный") || text.equals("обдув умеренный")) {
            return "обдув умеренный";
        }
        if (text.equals("средний") || text.equals("обдув средний")) {
            return "обдув средний";
        }
        if (text.equals("сильный") || text.equals("обдув сильный")) {
            return "обдув сильный";
        }
        if (text.equals("ближний")) {
            return "ближний свет";
        }
        if (text.equals("крышка") || text.equals("открой крышку") || text.equals("открыть крышку")) {
            return "открой багажник";
        }
        if (text.equals("закрой крышку") || text.equals("закрыть крышку")) {
            return "закрой багажник";
        }
        if (text.equals("климат вручную") || text.equals("ручной режим")) {
            return "выключи климат авто";
        }
        if (text.startsWith("климат ") && text.length() > 7) {
            String rest = text.substring(7);
            if (rest.matches("\\d+") || spokenClimate(rest)) {
                return "температура " + rest;
            }
        }
        return text;
    }

    private static boolean spokenClimate(String rest) {
        return rest.equals("шестнадцать") || rest.equals("семнадцать") || rest.equals("восемнадцать")
                || rest.equals("девятнадцать") || rest.equals("двадцать")
                || rest.equals("двадцать один") || rest.equals("двадцать два")
                || rest.equals("двадцать три") || rest.equals("двадцать четыре")
                || rest.equals("двадцать пять") || rest.equals("двадцать шесть")
                || rest.equals("двадцать семь") || rest.equals("двадцать восемь");
    }
}
