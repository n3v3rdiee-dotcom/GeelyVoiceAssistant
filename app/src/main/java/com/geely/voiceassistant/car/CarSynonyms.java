package com.geely.voiceassistant.car;

/** Alternate car wordings for commands this app already performs. */
final class CarSynonyms {
    private CarSynonyms() {
    }

    static String apply(String text) {
        if (text.equals("щетки вверх") || text.equals("дворники вверх")
                || text.equals("дворники в сервисный") || text.equals("дворники в сервисный режим")) {
            return "сервис дворников";
        }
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
        if (text.equals("открой крышку") || text.equals("открыть крышку")) {
            return "открой багажник";
        }
        if (text.equals("закрой крышку") || text.equals("закрыть крышку")) {
            return "закрой багажник";
        }
        if (text.equals("климат вручную") || text.equals("ручной режим")) {
            return "выключи климат авто";
        }
        return text;
    }
}
