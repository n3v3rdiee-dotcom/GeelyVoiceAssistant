package com.geely.voiceassistant.car;

import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Car command families and which models hide a family. Phrases are this app's own. */
public final class CarCatalog {
    public enum Kind { WRITE, STATUS }

    public static final class Family {
        public final String id;
        public final String title;
        public final String[] phrases;

        Family(String id, String title, String[] phrases) {
            this.id = id;
            this.title = title;
            this.phrases = phrases;
        }
    }

    public static final class Action {
        public final String family;
        public final Kind kind;
        public final int property;
        public final int area;
        public final int intTarget;
        public final float floatTarget;
        public final boolean floatValue;
        public final String success;

        Action(String family, Kind kind, int property, int area, int intTarget, float floatTarget,
                boolean floatValue, String success) {
            this.family = family;
            this.kind = kind;
            this.property = property;
            this.area = area;
            this.intTarget = intTarget;
            this.floatTarget = floatTarget;
            this.floatValue = floatValue;
            this.success = success;
        }
    }

    private CarCatalog() {
    }

    public static List<Family> families(String model) {
        List<Family> families = new ArrayList<Family>();
        families.add(new Family("temp", "Температура", new String[] {
                "сделай теплее", "сделай холоднее", "температура двадцать два"}));
        families.add(new Family("fan", "Вентилятор и обдув", new String[] {
                "вентилятор сильнее", "вентилятор слабее", "выключи обдув"}));
        families.add(new Family("direction", "Направление воздуха", new String[] {
                "воздух на стекло", "воздух в лицо"}));
        families.add(new Family("climate", "Кондиционер и режимы климата", new String[] {
                "включи кондиционер", "выключи кондиционер", "включи климат"}));
        families.add(new Family("glass", "Подогрев стёкол и зеркал", new String[] {
                "подогрей лобовое", "включи обогрев стекла"}));
        families.add(new Family("seats", "Сиденья и руль", new String[] {
                "подогрей сиденье", "подогрей руль"}));
        families.add(new Family("mirrors", "Зеркала", new String[] {
                "сложи зеркала", "разложи зеркала"}));
        families.add(new Family("windows", "Окна, люк и шторка", new String[] {
                "открой окно", "закрой окно"}));
        families.add(new Family("wipers", "Сервисный режим щёток", new String[] {
                "сервис дворников"}));
        families.add(new Family("drive", "Режимы вождения", new String[] {
                "режим спорт", "режим комфорт"}));
        families.add(new Family("prepare", "Подготовка машины", new String[] {
                "подготовь машину"}));
        if (!"preface".equals(model)) {
            families.add(new Family("ambience", "Атмосферная подсветка", new String[] {
                    "включи подсветку", "выключи подсветку"}));
        }
        families.add(new Family("lights", "Освещение", new String[] {
                "включи ближний свет", "выключи фары"}));
        families.add(new Family("status", "Состояние машины", new String[] {
                "какая температура", "сколько топлива", "какой запас хода"}));
        return families;
    }

    public static Action match(String phrase, SettingsStore settings) {
        String text = PhraseSplit.normalize(phrase);
        if (text.isEmpty()) {
            return null;
        }
        if (contains(text, "какая температура") || contains(text, "сколько топлива")
                || contains(text, "какой запас хода") || contains(text, "состояние машины")) {
            return status();
        }
        if (contains(text, "сделай теплее") || contains(text, "температура двадцать два")) {
            return write("temp", CarIds.TEMP, CarIds.ZONE_DRIVER, 0, 22f, true, "Ставлю температуру выше");
        }
        if (contains(text, "сделай холоднее")) {
            return write("temp", CarIds.TEMP, CarIds.ZONE_DRIVER, 0, 20f, true, "Ставлю температуру ниже");
        }
        if (contains(text, "вентилятор сильнее")) {
            return write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + 4, 0, false, "Усиливаю обдув");
        }
        if (contains(text, "вентилятор слабее") || contains(text, "выключи обдув")) {
            return write("fan", CarIds.FAN_SPEED, 0, 0, 0, false, "Ослабляю обдув");
        }
        if (contains(text, "воздух на стекло")) {
            return write("direction", CarIds.BLOWING, 0, CarIds.BLOWING_WINDOW, 0, false, "Воздух на стекло");
        }
        if (contains(text, "воздух в лицо")) {
            return write("direction", CarIds.BLOWING, 0, CarIds.BLOWING_FACE, 0, false, "Воздух в лицо");
        }
        if (contains(text, "включи кондиционер") || contains(text, "включи климат")) {
            return write("climate", CarIds.AC, 0, 1, 0, false, "Кондиционер включён");
        }
        if (contains(text, "выключи кондиционер")) {
            return write("climate", CarIds.AC, 0, 0, 0, false, "Кондиционер выключен");
        }
        if (contains(text, "подогрей лобовое") || contains(text, "обогрев стекла")) {
            return write("glass", CarIds.DEFROST_FRONT, 0, 1, 0, false, "Грею стекло");
        }
        if (contains(text, "подогрей сиденье")) {
            return write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, CarIds.SEAT_HEAT_1, 0, false, "Грею сиденье");
        }
        if (contains(text, "подогрей руль")) {
            return write("seats", CarIds.STEERING_HEAT, 0, CarIds.STEERING_HEAT_1, 0, false, "Грею руль");
        }
        if (contains(text, "сложи зеркала")) {
            return write("mirrors", CarIds.FOLD_MIRROR, 0, 1, 0, false, "Складываю зеркала");
        }
        if (contains(text, "разложи зеркала")) {
            return write("mirrors", CarIds.FOLD_MIRROR, 0, 0, 0, false, "Раскладываю зеркала");
        }
        if (contains(text, "открой окно")) {
            return write("windows", CarIds.WINDOW_POS, CarIds.ZONE_DRIVER, 100, 0, false, "Открываю окно");
        }
        if (contains(text, "закрой окно")) {
            return write("windows", CarIds.WINDOW_POS, CarIds.ZONE_DRIVER, 0, 0, false, "Закрываю окно");
        }
        if (contains(text, "сервис дворников")) {
            return write("wipers", CarIds.WIPER_SERVICE, 0, 1, 0, false, "Сервисный режим щёток");
        }
        if (contains(text, "режим спорт") || contains(text, "режим комфорт")) {
            return write("drive", CarIds.DRIVE_MODE, 0, 1, 0, false, "Меняю режим вождения");
        }
        if (contains(text, "подготовь машину")) {
            return write("prepare", CarIds.AC, 0, 1, 0, false, "Готовлю климат");
        }
        if (contains(text, "включи подсветку")) {
            return write("ambience", CarIds.AMBIENCE, 0, 1, 0, false, "Подсветка включена");
        }
        if (contains(text, "выключи подсветку")) {
            return write("ambience", CarIds.AMBIENCE, 0, 0, 0, false, "Подсветка выключена");
        }
        if (contains(text, "ближний свет")) {
            return write("lights", CarIds.EXTERIOR_LIGHT, 0, CarIds.LIGHT_LOW, 0, false, "Ближний свет");
        }
        if (contains(text, "выключи фары")) {
            return write("lights", CarIds.EXTERIOR_LIGHT, 0, 0, 0, false, "Фары выключены");
        }
        return null;
    }

    public static boolean hiddenOnModel(String family, String model) {
        return "ambience".equals(family) && "preface".equals(model);
    }

    private static Action status() {
        return new Action("status", Kind.STATUS, 0, 0, 0, 0, false, "");
    }

    private static Action write(String family, int property, int area, int intTarget, float floatTarget,
            boolean floatValue, String success) {
        return new Action(family, Kind.WRITE, property, area, intTarget, floatTarget, floatValue, success);
    }

    private static boolean contains(String text, String phrase) {
        return text.contains(phrase.toLowerCase(Locale.ROOT));
    }
}
