package com.geely.voiceassistant.car;

import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.PhraseCorrect;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Car command families and which models hide a family. Phrases are this app's own. */
public final class CarCatalog {
    public enum Kind { WRITE, STATUS, OUTSIDE, WINDOWS }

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
        public final Action[] then;
        public final int adjust;

        Action(String family, Kind kind, int property, int area, int intTarget, float floatTarget,
                boolean floatValue, String success, Action[] then) {
            this(family, kind, property, area, intTarget, floatTarget, floatValue, success, then, 0);
        }

        Action(String family, Kind kind, int property, int area, int intTarget, float floatTarget,
                boolean floatValue, String success, Action[] then, int adjust) {
            this.family = family;
            this.kind = kind;
            this.property = property;
            this.area = area;
            this.intTarget = intTarget;
            this.floatTarget = floatTarget;
            this.floatValue = floatValue;
            this.success = success;
            this.then = then;
            this.adjust = adjust;
        }
    }

    private CarCatalog() {
    }

    public static List<Family> families(String model) {
        List<Family> families = new ArrayList<Family>();
        families.add(new Family("temp", "Температура", new String[] {
                "сделай теплее", "сделай холоднее", "температура двадцать два"}));
        families.add(new Family("fan", "Вентилятор и обдув", new String[] {
                "вентилятор сильнее", "вентилятор слабее", "выключи обдув", "вентилятор 5"}));
        families.add(new Family("direction", "Направление воздуха", new String[] {
                "воздух на стекло", "воздух в лицо", "обдув на ноги"}));
        families.add(new Family("climate", "Кондиционер и режимы климата", new String[] {
                "включи кондиционер", "выключи кондиционер", "включи климат",
                "включи климат контроль", "выключи климат контроль", "кондиционер эко",
                "климат авто", "рециркуляция"}));
        families.add(new Family("glass", "Подогрев стёкол и зеркал", new String[] {
                "подогрев лобового", "выключи подогрев лобового", "подогрев заднего стекла",
                "максимальный обдув стекла"}));
        families.add(new Family("seats", "Сиденья и руль", new String[] {
                "подогрей сиденье", "подогрей руль", "вентиляция сиденья"}));
        families.add(new Family("mirrors", "Зеркала", new String[] {
                "сложи зеркала", "разложи зеркала"}));
        families.add(new Family("windows", "Окна, люк, шторка и багажник", new String[] {
                "открой окно", "закрой окно", "открой люк", "открой багажник"}));
        families.add(new Family("wipers", "Сервисный режим щёток", new String[] {
                "сервис дворников", "выключи сервис дворников"}));
        families.add(new Family("drive", "Режимы вождения", new String[] {
                "режим спорт", "режим комфорт", "режим эконом"}));
        families.add(new Family("prepare", "Подготовка машины", new String[] {
                "подготовь машину", "зимний режим", "проветри салон"}));
        if (!"preface".equals(model)) {
            families.add(new Family("ambience", "Атмосферная подсветка", new String[] {
                    "включи подсветку", "выключи подсветку"}));
        }
        families.add(new Family("lights", "Освещение", new String[] {
                "включи ближний свет", "выключи фары", "габариты", "свет в салоне"}));
        families.add(new Family("status", "Состояние машины", new String[] {
                "какая температура", "сколько топлива", "какой запас хода",
                "температура за бортом", "состояние окон"}));
        return families;
    }

    public static List<String> spokenPhrases() {
        List<String> phrases = new ArrayList<String>();
        for (Family family : families("atlas")) {
            for (String phrase : family.phrases) {
                phrases.add(phrase);
            }
        }
        phrases.add("подогрев лобового стекла");
        phrases.add("включи кондиционер");
        phrases.add("вентилятор сильнее");
        phrases.add("какая температура");
        String[] extra = {
                "выключи кондиционер", "включи кондер", "выключи кондер",
                "включи климат контроль", "выключи климат контроль", "включи печку", "выключи печку",
                "кондиционер эконом", "выключи кондиционер эко", "климат авто", "выключи климат авто",
                "кондиционер максимум", "выключи кондиционер максимум",
                "рециркуляция", "выключи рециркуляцию", "свежий воздух",
                "температура 16", "температура 17", "температура 18", "температура 19",
                "температура 20", "температура 21", "температура 22", "температура 23",
                "температура 24", "температура 25", "температура 26", "температура 27",
                "температура 28", "климат 22", "климат 25",
                "температура двадцать два", "климат двадцать два",
                "температура двадцать пять", "климат двадцать пять",
                "сделай теплее", "сделай холоднее", "прибавь температуру", "убавь температуру",
                "вентилятор 1", "вентилятор 2", "вентилятор 3", "вентилятор 4", "вентилятор 5",
                "вентилятор 6", "вентилятор 7", "вентилятор 8", "вентилятор 9",
                "обдув мягкий", "обдув умеренный", "обдув средний", "обдув повышенный", "обдув сильный",
                "прибавь вентилятор", "убавь вентилятор",
                "воздух на стекло", "воздух в лицо", "обдув на ноги", "обдув на лицо и ноги",
                "обдув на лицо и стекло", "обдув на ноги и стекло", "обдув везде",
                "подогрев лобового", "выключи подогрев лобового", "электро лоб",
                "подогрев заднего стекла", "выключи подогрев заднего стекла",
                "подогрев зеркал", "выключи подогрев зеркал",
                "максимальный обдув стекла", "выключи максимальный обдув стекла",
                "подогрей сиденье", "выключи подогрев сиденья", "подогрев водителя",
                "подогрев пассажира", "подогрев передних сидений", "подогрев задних сидений",
                "подогрев сиденья два", "подогрев сиденья три",
                "вентиляция сиденья", "выключи вентиляцию сиденья", "вентиляция пассажира",
                "подогрей руль", "подогрев руля два", "подогрев руля три", "выключи подогрев руля",
                "открой окно", "закрой окно", "открой окно пассажира", "открой заднее окно",
                "открой все окна", "закрой все окна", "открой окно на 50",
                "открой люк", "закрой люк", "приоткрой люк", "открой шторку", "закрой шторку",
                "открой багажник", "закрой багажник",
                "сервис дворников", "выключи сервис дворников",
                "сервис задней щетки", "выключи сервис задней щетки",
                "режим спорт", "режим комфорт", "режим эконом", "режим спорт плюс",
                "режим бездорожье", "режим смарт", "режим пауэр", "режим снег",
                "режим песок", "режим грязь", "режим камни",
                "подготовь машину", "зимний режим", "проветри салон", "закрой все",
                "мне холодно", "мне жарко", "разморозка", "летний режим",
                "выключи все подогревы",
                "включи подсветку", "выключи подсветку",
                "включи ближний свет", "выключи фары", "габариты", "автоматический свет",
                "свет в салоне", "выключи свет в салоне",
                "яркость минимум", "яркость максимум",
                "температура за бортом", "температура на улице", "состояние окон",
                "какая температура салона", "сколько бензина", "запас хода"
        };
        for (String phrase : extra) {
            phrases.add(phrase);
        }
        return phrases;
    }

    public static Action match(String phrase, SettingsStore settings) {
        String text = CarSynonyms.apply(PhraseCorrect.fix(phrase, spokenPhrases()));
        if (text.isEmpty()) {
            return null;
        }
        boolean off = has(text, "выключи") || has(text, "отключи") || has(text, "выключить")
                || has(text, "отключить");
        Action combined = combined(text, settings);
        if (combined != null) {
            return combined;
        }
        if (has(text, "за бортом") || has(text, "на улице") || has(text, "снаружи")
                || has(text, "внешняя")) {
            return read("status", Kind.OUTSIDE);
        }
        if (has(text, "состояние окон") || has(text, "какие окна")) {
            return read("windows", Kind.WINDOWS);
        }
        if (has(text, "какая температура") || has(text, "температура салона")
                || has(text, "сколько топлива") || has(text, "сколько бензина")
                || has(text, "сколько осталось") || has(text, "уровень топлива")
                || has(text, "уровень бензина") || has(text, "запас хода")
                || has(text, "сколько проеду") || has(text, "сколько километров")
                || has(text, "хватит бензина") || has(text, "хватит топлива")
                || has(text, "состояние машины")) {
            return status();
        }
        if (windshieldHeatPhrase(text)) {
            int heat = windshieldHeatId(settings);
            if (off) {
                return write("glass", heat, 0, 0, 0, false, "Подогрев лобового выключен");
            }
            return write("glass", heat, 0, 1, 0, false, "Подогрев лобового включён");
        }
        if ((has(text, "задн") && has(text, "стекл")) && (has(text, "подогрев") || has(text, "обогрев")
                || has(text, "подогрей") || has(text, "обогрей") || has(text, "размороз"))) {
            if (off) {
                return write("glass", CarIds.DEFROST_REAR, 0, 0, 0, false, "Подогрев заднего стекла выключен");
            }
            return write("glass", CarIds.DEFROST_REAR, 0, 1, 0, false, "Подогрев заднего стекла включён");
        }
        if (has(text, "зеркал") && (has(text, "подогрев") || has(text, "обогрев")
                || has(text, "подогрей") || has(text, "обогрей"))) {
            if (off) {
                return write("glass", CarIds.DEFROST_REAR, 0, 0, 0, false, "Подогрев зеркал выключен");
            }
            return write("glass", CarIds.DEFROST_REAR, 0, 1, 0, false, "Подогрев зеркал включён");
        }
        if (has(text, "максимальный обдув") || has(text, "максимальн обдув")) {
            if (off) {
                return write("direction", CarIds.DEFROST_FRONT, CarIds.ZONE_ALL, 0, 0, false,
                        "Максимальный обдув стекла выключен");
            }
            return write("direction", CarIds.DEFROST_FRONT, CarIds.ZONE_ALL, 1, 0, false,
                    "Максимальный обдув стекла");
        }
        Integer degrees = climateDegrees(text);
        if (degrees != null && degrees >= 16 && degrees <= 28
                && !has(text, "салон") && !has(text, "бортом")) {
            return temperature(degrees, "Ставлю температуру " + degrees);
        }
        if (has(text, "сделай теплее") || has(text, "теплее") || has(text, "прибавь температуру")) {
            return stepTemp(1, "Ставлю температуру выше");
        }
        if (has(text, "сделай холоднее") || has(text, "холоднее") || has(text, "убавь температуру")) {
            return stepTemp(-1, "Ставлю температуру ниже");
        }
        Integer fan = fanLevel(text);
        if (fan != null) {
            return write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + fan - 1, 0, false,
                    "Вентилятор " + fan);
        }
        if (has(text, "вентилятор сильнее") || has(text, "прибавь вентилятор") || has(text, "прибавь обдув")) {
            return write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + 4, 0, false, "Усиливаю обдув");
        }
        if (has(text, "вентилятор слабее") || has(text, "убавь вентилятор") || has(text, "убавь обдув")
                || has(text, "выключи обдув")) {
            return write("fan", CarIds.FAN_SPEED, 0, 0, 0, false, "Ослабляю обдув");
        }
        Action direction = direction(text);
        if (direction != null) {
            return direction;
        }
        if (has(text, "рециркуляц") || has(text, "циркуляц")) {
            if (off || has(text, "свеж")) {
                int outside = "monjaro".equals(model(settings)) ? 0 : CarIds.CIRCULATION_OUTSIDE;
                return write("climate", CarIds.CIRCULATION, 0, outside, 0, false,
                        "Приток свежего воздуха");
            }
            return write("climate", CarIds.CIRCULATION, 0, CarIds.CIRCULATION_INNER, 0, false,
                    "Рециркуляция включена");
        }
        if (has(text, "кондиционер эко") || has(text, "кондиционер эконом") || has(text, "кондер эко")) {
            if (off) {
                return write("climate", CarIds.ECO, 0, 0, 0, false, "Эко-кондиционер выключен");
            }
            return write("climate", CarIds.ECO, 0, 1, 0, false, "Эко-кондиционер включён");
        }
        if (has(text, "климат авто") || has(text, "авто режим") || has(text, "авторежим")) {
            int zone = "monjaro".equals(model(settings)) ? CarIds.ZONE_ALL : CarIds.ZONE_DRIVER;
            if (off || has(text, "ручн")) {
                return write("climate", CarIds.AUTO, zone, 0, 0, false, "Авто-режим выключен");
            }
            return write("climate", CarIds.AUTO, zone, 1, 0, false, "Авто-режим включён");
        }
        if (has(text, "кондиционер максимум") || has(text, "максимальный кондиционер")) {
            return write("climate", CarIds.AC_MAX, 0, off ? 0 : 1, 0, false,
                    off ? "Максимальный кондиционер выключен" : "Максимальный кондиционер");
        }
        if (climatePowerPhrase(text)) {
            if (off) {
                return write("climate", CarIds.POWER, 0, 0, 0, false, "Климат выключен");
            }
            return write("climate", CarIds.POWER, 0, 1, 0, false, "Климат включён");
        }
        if (acPhrase(text)) {
            if (off) {
                return write("climate", CarIds.AC, 0, 0, 0, false, "Кондиционер выключен");
            }
            return write("climate", CarIds.AC, 0, 1, 0, false, "Кондиционер включён");
        }
        Action seat = seat(text, off);
        if (seat != null) {
            return seat;
        }
        if (has(text, "руль") || has(text, "руля")) {
            if (off) {
                return write("seats", CarIds.STEERING_HEAT, 0, 0, 0, false, "Подогрев руля выключен");
            }
            int level = level(text);
            int value = level == 2 ? CarIds.STEERING_HEAT_2 : level == 3 ? CarIds.STEERING_HEAT_3
                    : CarIds.STEERING_HEAT_1;
            return write("seats", CarIds.STEERING_HEAT, 0, value, 0, false, "Грею руль");
        }
        if (has(text, "сложи зеркала") || has(text, "сложить зеркала")) {
            return write("mirrors", CarIds.FOLD_MIRROR, 0, 1, 0, false, "Складываю зеркала");
        }
        if (has(text, "разложи зеркала") || has(text, "разложить зеркала")) {
            return write("mirrors", CarIds.FOLD_MIRROR, 0, 0, 0, false, "Раскладываю зеркала");
        }
        Action body = windows(text, settings);
        if (body != null) {
            return body;
        }
        if (has(text, "багажник") || has(text, "крышк")) {
            if (off || has(text, "закрой") || has(text, "закрыть")) {
                return write("windows", CarIds.DOOR, CarIds.ZONE_TRUNK, 0, 0, false, "Закрываю багажник");
            }
            return write("windows", CarIds.DOOR, CarIds.ZONE_TRUNK, 1, 0, false, "Открываю багажник");
        }
        if (wiperPhrase(text)) {
            boolean rear = has(text, "задн");
            boolean turningOff = off || has(text, "опусти") || has(text, "верни") || has(text, "вернуть");
            int value = turningOff ? 0 : 1;
            if (rear) {
                return write("wipers", CarIds.WIPER_SERVICE, CarIds.ZONE_PASSENGER, value, 0, false,
                        turningOff ? "Сервисный режим задней щётки выключен" : "Сервисный режим задней щётки");
            }
            Action front = write("wipers", CarIds.WIPER_SERVICE, CarIds.ZONE_DRIVER, value, 0, false,
                    turningOff ? "Сервисный режим щёток выключен" : "Сервисный режим щёток");
            if ("atlas".equals(model(settings))) {
                return sequence(front.success, front,
                        write("wipers", CarIds.WIPER_SERVICE, CarIds.ZONE_PASSENGER, value, 0, false, ""));
            }
            return front;
        }
        Action drive = drive(text);
        if (drive != null) {
            return drive;
        }
        if (has(text, "подготовь машину") || has(text, "приготовь машину")) {
            return write("prepare", CarIds.AC, 0, 1, 0, false, "Готовлю климат");
        }
        if (has(text, "подсветк")) {
            int property = "monjaro".equals(model(settings)) ? CarIds.AMBIENCE_MONJARO : CarIds.AMBIENCE;
            if (off) {
                return write("ambience", property, 0, 0, 0, false, "Подсветка выключена");
            }
            return write("ambience", property, 0, 1, 0, false, "Подсветка включена");
        }
        if (has(text, "яркост")) {
            int value = has(text, "минимум") ? 0 : has(text, "максимум") ? 15 : 8;
            return new Action("lights", Kind.WRITE, CarIds.BRIGHTNESS, CarIds.ZONE_ALL, 0, value, true,
                    "Меняю яркость", null);
        }
        Action lights = lights(text, off);
        if (lights != null) {
            return lights;
        }
        return null;
    }

    public static boolean hiddenOnModel(String family, String model) {
        return "ambience".equals(family) && "preface".equals(effective(model));
    }

    public static boolean unavailableOnModel(Action action, String model) {
        if (action == null) {
            return false;
        }
        String chosen = effective(model);
        if (hiddenOnModel(action.family, chosen)) {
            return true;
        }
        if (action.property == CarIds.EXTERIOR_LIGHT && !"preface".equals(chosen)) {
            return true;
        }
        if ("monjaro".equals(chosen) && action.property == CarIds.BRIGHTNESS) {
            return true;
        }
        if ("preface".equals(chosen) && (action.property == CarIds.SUNROOF_TILT
                || (action.property == CarIds.WINDOW_POS
                && (action.area == CarIds.ZONE_SUNROOF || action.area == CarIds.ZONE_SUNSHADE
                || action.area == CarIds.ZONE_SUNSHADE_MONJARO)))) {
            return true;
        }
        if (("monjaro".equals(chosen) || "preface".equals(chosen))
                && action.property == CarIds.WIPER_SERVICE && action.area == CarIds.ZONE_PASSENGER) {
            return true;
        }
        if (action.then != null) {
            for (Action step : action.then) {
                if (unavailableOnModel(step, chosen)) {
                    return true;
                }
            }
        }
        return false;
    }

    static int windshieldHeatId(SettingsStore settings) {
        return windshieldHeatId(model(settings));
    }

    static int windshieldHeatId(String model) {
        String chosen = effective(model);
        if ("preface".equals(chosen)) {
            return CarIds.WINDSHIELD_HEAT_PREFACE;
        }
        if ("monjaro".equals(chosen)) {
            return CarIds.WINDSHIELD_HEAT_MONJARO;
        }
        return CarIds.WINDSHIELD_HEAT_ATLAS;
    }

    static String model(SettingsStore settings) {
        return settings == null ? "atlas" : settings.effectiveCarModel();
    }

    private static String effective(String model) {
        if (model == null || model.isEmpty() || "other".equals(model) || "other_test".equals(model)) {
            return "atlas";
        }
        return model;
    }

    private static Action combined(String text, SettingsStore settings) {
        if (has(text, "проветри салон") || has(text, "проветри машин") || has(text, "проветрить")
                || has(text, "режим проветривания")) {
            return sequence("Проветриваю салон",
                    window(CarIds.WINDOW_ROW_1_LEFT, 50),
                    window(CarIds.WINDOW_ROW_1_RIGHT, 50),
                    window(CarIds.WINDOW_ROW_2_LEFT, 50),
                    window(CarIds.WINDOW_ROW_2_RIGHT, 50),
                    window(CarIds.ZONE_SUNROOF, 100),
                    write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + 8, 0, false, ""));
        }
        if (has(text, "закрой все") || has(text, "закрой всё") || has(text, "закрой машину")) {
            return sequence("Закрываю окна, люк и шторку",
                    window(CarIds.WINDOW_ROW_1_LEFT, 0),
                    window(CarIds.WINDOW_ROW_1_RIGHT, 0),
                    window(CarIds.WINDOW_ROW_2_LEFT, 0),
                    window(CarIds.WINDOW_ROW_2_RIGHT, 0),
                    window(CarIds.ZONE_SUNROOF, 0),
                    window(sunshadeZone(settings), 0));
        }
        if (has(text, "зимн")) {
            return sequence("Зимний режим",
                    temperature(24, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, CarIds.SEAT_HEAT_2, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, CarIds.STEERING_HEAT_2, 0, false, ""));
        }
        if (has(text, "сильно холодно") || has(text, "сильно замерз")) {
            return sequence("Грею сильнее",
                    temperature(28, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, CarIds.SEAT_HEAT_3, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, CarIds.STEERING_HEAT_3, 0, false, ""),
                    blow(CarIds.BLOWING_FACE_LEG, ""));
        }
        if (has(text, "мне холодно") || text.equals("холодно") || has(text, "замерз")
                || has(text, "согрей")) {
            return sequence("Согреваю",
                    temperature(24, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, CarIds.SEAT_HEAT_2, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, CarIds.STEERING_HEAT_2, 0, false, ""));
        }
        if (has(text, "разморозк")) {
            return sequence("Включаю разморозку",
                    write("glass", windshieldHeatId(settings), 0, 1, 0, false, ""),
                    write("glass", CarIds.DEFROST_REAR, 0, 1, 0, false, ""));
        }
        if (has(text, "сильно жарко")) {
            return sequence("Охлаждаю сильнее",
                    write("climate", CarIds.AC_MAX, 0, 1, 0, false, ""),
                    write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, CarIds.SEAT_VENT_1 + 2, 0, false, ""));
        }
        if (has(text, "мне жарко") || text.equals("жарко")) {
            return sequence("Охлаждаю",
                    temperature(19, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, 0, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, 0, 0, false, ""),
                    write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, CarIds.SEAT_VENT_1, 0, false, ""),
                    write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + 4, 0, false, ""));
        }
        if (has(text, "летн")) {
            return sequence("Летний режим",
                    temperature(20, ""),
                    write("climate", CarIds.AC, 0, 1, 0, false, ""),
                    write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, CarIds.SEAT_VENT_1 + 1, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, 0, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, 0, 0, false, ""),
                    window(sunshadeZone(settings), 100));
        }
        if ((has(text, "все") || has(text, "всё")) && (has(text, "подогрев") || has(text, "обогрев")
                || has(text, "вентиляц"))) {
            return sequence("Выключаю подогревы",
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, 0, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_PASSENGER, 0, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_REAR_LEFT, 0, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_REAR_RIGHT, 0, 0, false, ""),
                    write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, 0, 0, false, ""),
                    write("seats", CarIds.SEAT_VENT, CarIds.ZONE_PASSENGER, 0, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, 0, 0, false, ""));
        }
        return null;
    }

    private static Action direction(String text) {
        boolean face = has(text, "лицо");
        boolean legs = has(text, "ног");
        boolean glass = has(text, "стекл") || has(text, "лобов");
        boolean blow = has(text, "обдув") || has(text, "воздух");
        if (!blow && !(face || legs || glass)) {
            return null;
        }
        if (!blow && !has(text, "воздух")) {
            return null;
        }
        if (face && legs && glass) {
            return blow(CarIds.BLOWING_ALL, "Воздух везде");
        }
        if (has(text, "везде") || has(text, "всюду")) {
            return blow(CarIds.BLOWING_ALL, "Воздух везде");
        }
        if (face && legs) {
            return blow(CarIds.BLOWING_FACE_LEG, "Воздух в лицо и на ноги");
        }
        if (face && glass) {
            return blow(CarIds.BLOWING_FACE_WINDOW, "Воздух в лицо и на стекло");
        }
        if (legs && glass) {
            return blow(CarIds.BLOWING_LEG_WINDOW, "Воздух на ноги и стекло");
        }
        if (legs) {
            return blow(CarIds.BLOWING_LEG, "Воздух на ноги");
        }
        if (glass) {
            return blow(CarIds.BLOWING_WINDOW, "Воздух на стекло");
        }
        if (face) {
            return blow(CarIds.BLOWING_FACE, "Воздух в лицо");
        }
        return null;
    }

    private static Action seat(String text, boolean off) {
        boolean vent = has(text, "вентиляц") || has(text, "обдув сиден");
        boolean heat = has(text, "сиден") || has(text, "подогрей сиденье")
                || ((has(text, "водител") || has(text, "пассажир") || has(text, "задн")
                || has(text, "передн"))
                && (has(text, "подогрев") || has(text, "обогрев")));
        if (!vent && !heat) {
            return null;
        }
        int chosen = level(text);
        int heatValue = off ? 0 : chosen == 2 ? CarIds.SEAT_HEAT_2 : chosen == 3 ? CarIds.SEAT_HEAT_3
                : CarIds.SEAT_HEAT_1;
        int ventValue = off ? 0 : CarIds.SEAT_VENT_1 + Math.max(0, chosen - 1);
        boolean row = !has(text, "водител") && !has(text, "пассажир") && !has(text, "лев") && !has(text, "прав");
        if (row && has(text, "передн")) {
            if (vent) {
                return sequence(off ? "Вентиляция передних сидений выключена" : "Вентиляция передних сидений",
                        write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, ventValue, 0, false, ""),
                        write("seats", CarIds.SEAT_VENT, CarIds.ZONE_PASSENGER, ventValue, 0, false, ""));
            }
            return sequence(off ? "Подогрев передних сидений выключен" : "Грею передние сиденья",
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, heatValue, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_PASSENGER, heatValue, 0, false, ""));
        }
        if (row && has(text, "задн")) {
            return sequence(off ? "Подогрев задних сидений выключен" : "Грею задние сиденья",
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_REAR_LEFT, heatValue, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_REAR_RIGHT, heatValue, 0, false, ""));
        }
        int zone = CarIds.ZONE_DRIVER;
        if (has(text, "пассажир")) {
            zone = CarIds.ZONE_PASSENGER;
        } else if (has(text, "задн") && has(text, "прав")) {
            zone = CarIds.ZONE_REAR_RIGHT;
        } else if (has(text, "задн")) {
            zone = CarIds.ZONE_REAR_LEFT;
        }
        if (vent) {
            return write("seats", CarIds.SEAT_VENT, zone, ventValue, 0, false,
                    off ? "Вентиляция сиденья выключена" : "Вентиляция сиденья");
        }
        return write("seats", CarIds.SEAT_HEAT, zone, heatValue, 0, false,
                off ? "Подогрев сиденья выключен" : "Грею сиденье");
    }

    private static Action windows(String text, SettingsStore settings) {
        if (!has(text, "крышк") && (has(text, "люк") || has(text, "крыш"))) {
            if (has(text, "проветр") || has(text, "приоткрой")) {
                int zone = "monjaro".equals(model(settings)) ? 0 : CarIds.ZONE_SUNROOF;
                return write("windows", CarIds.SUNROOF_TILT, zone, 1, 0, false, "Люк на проветривание");
            }
            if (has(text, "закрой") || has(text, "закрыть")) {
                return window(CarIds.ZONE_SUNROOF, 0, "Закрываю люк");
            }
            return window(CarIds.ZONE_SUNROOF, 100, "Открываю люк");
        }
        if (has(text, "шторк") || has(text, "панорам")) {
            int position = has(text, "половин") ? 50 : (has(text, "закрой") || has(text, "закрыть") ? 0 : 100);
            return window(sunshadeZone(settings), position,
                    position == 0 ? "Закрываю шторку" : "Открываю шторку");
        }
        if (!(has(text, "окно") || has(text, "окна") || has(text, "окн"))) {
            return null;
        }
        boolean close = has(text, "закрой") || has(text, "закрыть");
        boolean open = has(text, "открой") || has(text, "открыть") || has(text, "курить");
        if (!close && !open) {
            return null;
        }
        Integer percent = firstNumber(text);
        int position = close ? 0 : percent == null ? 100 : Math.max(0, Math.min(100, percent));
        if (has(text, "все окна") || has(text, "все окн")) {
            return sequence(close ? "Закрываю все окна" : "Открываю все окна",
                    window(CarIds.WINDOW_ROW_1_LEFT, position),
                    window(CarIds.WINDOW_ROW_1_RIGHT, position),
                    window(CarIds.WINDOW_ROW_2_LEFT, position),
                    window(CarIds.WINDOW_ROW_2_RIGHT, position));
        }
        int zone = CarIds.WINDOW_ROW_1_LEFT;
        if (has(text, "пассажир") || has(text, "правое окно") || has(text, "прав")) {
            zone = CarIds.WINDOW_ROW_1_RIGHT;
        }
        if (has(text, "задн") && has(text, "лев")) {
            zone = CarIds.WINDOW_ROW_2_LEFT;
        } else if (has(text, "задн")) {
            zone = CarIds.WINDOW_ROW_2_RIGHT;
        } else if (has(text, "левое окно") || has(text, "водител")) {
            zone = CarIds.WINDOW_ROW_1_LEFT;
        }
        return window(zone, position, close ? "Закрываю окно" : "Открываю окно");
    }

    private static Action drive(String text) {
        if (has(text, "режим спорт") || text.equals("спорт")) {
            return write("drive", CarIds.DRIVE_MODE, 0, CarIds.DRIVE_SPORT, 0, false, "Режим спорт");
        }
        if (has(text, "режим комфорт") || text.equals("комфорт")) {
            return write("drive", CarIds.DRIVE_MODE, 0, CarIds.DRIVE_COMFORT, 0, false, "Режим комфорт");
        }
        Integer mode = null;
        String label = null;
        if (has(text, "спорт плюс") || has(text, "спортплюс")) {
            mode = CarIds.DRIVE_SPORT_PLUS;
            label = "Спорт плюс";
        } else if (has(text, "эконом") || has(text, "режим эко")) {
            mode = CarIds.DRIVE_ECO;
            label = "Эконом";
        } else if (has(text, "бездорож")) {
            mode = CarIds.DRIVE_OFFROAD;
            label = "Бездорожье";
        } else if (has(text, "смарт") || has(text, "интеллект") || has(text, "адаптив")) {
            mode = CarIds.DRIVE_ADAPTIVE;
            label = "Интеллектуальный режим";
        } else if (has(text, "пауэр") || has(text, "форсаж") || has(text, "мощност")) {
            mode = CarIds.DRIVE_POWER;
            label = "Мощность";
        } else if (has(text, "снег")) {
            mode = CarIds.DRIVE_SNOW;
            label = "Снег";
        } else if (has(text, "песок")) {
            mode = CarIds.DRIVE_SAND;
            label = "Песок";
        } else if (has(text, "гряз")) {
            mode = CarIds.DRIVE_MUD;
            label = "Грязь";
        } else if (has(text, "камн") || has(text, "скал")) {
            mode = CarIds.DRIVE_ROCK;
            label = "Камни";
        }
        if (mode == null) {
            return null;
        }
        return write("drive", CarIds.DRIVE_MODE, 0, mode, 0, false, label);
    }

    private static Action lights(String text, boolean off) {
        if (has(text, "свет в салоне") || has(text, "свет водителя") || has(text, "весь свет")
                || has(text, "салонный свет")) {
            int value = off ? 0 : 1;
            return sequence(off ? "Свет в салоне выключен" : "Свет в салоне включён",
                    write("lights", CarIds.READING_LIGHT, CarIds.ZONE_DRIVER, value, 0, false, ""),
                    write("lights", CarIds.READING_LIGHT, CarIds.ZONE_PASSENGER, value, 0, false, ""),
                    write("lights", CarIds.READING_LIGHT, CarIds.ZONE_REAR_LEFT, value, 0, false, ""),
                    write("lights", CarIds.READING_LIGHT, CarIds.ZONE_REAR_RIGHT, value, 0, false, ""));
        }
        if (has(text, "габарит") || has(text, "позицион")) {
            return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, off ? 0 : CarIds.LIGHT_PARK, 0, false,
                    off ? "Габариты выключены" : "Габариты");
        }
        if (has(text, "автоматический свет") || has(text, "авто свет") || has(text, "свет авто")) {
            return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, CarIds.LIGHT_AUTO, 0, false,
                    "Автоматический свет");
        }
        if (has(text, "ближний свет") || has(text, "включи фары")) {
            return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, CarIds.LIGHT_LOW, 0, false, "Ближний свет");
        }
        if (has(text, "выключи фары") || has(text, "отключи фары") || has(text, "выключи внешн")) {
            return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, 0, 0, false, "Фары выключены");
        }
        return null;
    }

    private static boolean windshieldHeatPhrase(String text) {
        if (has(text, "обдув") || has(text, "задн")) {
            return false;
        }
        boolean glass = has(text, "лобов") || has(text, "лобовое") || has(text, "стекл");
        boolean heat = has(text, "подогрев") || has(text, "обогрев") || has(text, "подогрей")
                || has(text, "обогрей") || has(text, "размороз") || has(text, "электро лоб");
        return glass && heat || has(text, "электро лоб") || has(text, "электро лобовое");
    }

    private static boolean climatePowerPhrase(String text) {
        return has(text, "климат контроль") || has(text, "климат-контроль") || has(text, "печку")
                || has(text, "печка");
    }

    private static boolean acPhrase(String text) {
        return has(text, "кондиционер") || has(text, "кондер") || has(text, "включи климат")
                || has(text, "выключи климат") || has(text, "отключи климат");
    }

    private static boolean wiperPhrase(String text) {
        return has(text, "дворник") || has(text, "щетк") || has(text, "щёток");
    }

    private static Integer fanLevel(String text) {
        if (!(has(text, "вентилятор") || has(text, "обдув"))) {
            return null;
        }
        if (has(text, "сильнее") || has(text, "слабее") || has(text, "прибавь") || has(text, "убавь")) {
            return null;
        }
        if (has(text, "мягк") || has(text, "тих")) {
            return 2;
        }
        if (has(text, "умерен")) {
            return 4;
        }
        if (has(text, "средн")) {
            return 5;
        }
        if (has(text, "повышен")) {
            return 7;
        }
        if (has(text, "сильн") || has(text, "интенсив")) {
            return 8;
        }
        Integer number = firstNumber(text);
        if (number != null && number >= 1 && number <= 9) {
            return number;
        }
        return null;
    }

    private static int level(String text) {
        if (has(text, "три") || has(text, "3") || has(text, "сильн")) {
            return 3;
        }
        if (has(text, "два") || has(text, "2") || has(text, "средн")) {
            return 2;
        }
        return 1;
    }

    private static Integer climateDegrees(String text) {
        if (!has(text, "температура") && !has(text, "градус") && !has(text, "климат")) {
            return null;
        }
        return firstNumber(text);
    }

    private static Integer numberAfter(String text, String first, String second) {
        if (!has(text, first) && !has(text, second)) {
            return null;
        }
        return firstNumber(text);
    }

    private static Integer firstNumber(String text) {
        String[] words = text.split(" ");
        for (String word : words) {
            if (word.matches("\\d+")) {
                return Integer.parseInt(word);
            }
        }
        Integer spoken = spokenTemperature(text);
        if (spoken != null) {
            return spoken;
        }
        for (String word : words) {
            Integer named = namedNumber(word);
            if (named != null) {
                return named;
            }
        }
        return null;
    }

    private static Integer spokenTemperature(String text) {
        String[][] values = {
                {"двадцать восемь", "28"}, {"двадцать семь", "27"}, {"двадцать шесть", "26"},
                {"двадцать пять", "25"}, {"двадцать четыре", "24"}, {"двадцать три", "23"},
                {"двадцать два", "22"}, {"двадцать один", "21"}, {"двадцать", "20"},
                {"девятнадцать", "19"}, {"восемнадцать", "18"}, {"семнадцать", "17"},
                {"шестнадцать", "16"}
        };
        for (String[] value : values) {
            if (has(text, value[0])) {
                return Integer.parseInt(value[1]);
            }
        }
        return null;
    }

    private static Action stepTemp(int adjust, String success) {
        return new Action("temp", Kind.WRITE, CarIds.TEMP, CarIds.ZONE_DRIVER, 0, 0, true,
                success, null, adjust);
    }

    private static Action temperature(int degrees, String success) {
        return write("temp", CarIds.TEMP, CarIds.ZONE_DRIVER, 0, degrees, true, success);
    }

    private static Action window(int zone, int position) {
        return window(zone, position, "");
    }

    private static Action window(int zone, int position, String success) {
        return write("windows", CarIds.WINDOW_POS, zone, 0, position, true, success);
    }

    private static Action blow(int mode, String success) {
        return write("direction", CarIds.BLOWING, CarIds.ZONE_ROW_1_ALL, mode, 0, false, success);
    }

    private static int sunshadeZone(SettingsStore settings) {
        return "monjaro".equals(model(settings)) ? CarIds.ZONE_SUNSHADE_MONJARO : CarIds.ZONE_SUNSHADE;
    }

    private static Integer namedNumber(String word) {
        if ("один".equals(word) || "одна".equals(word)) return 1;
        if ("два".equals(word) || "две".equals(word)) return 2;
        if ("три".equals(word)) return 3;
        if ("четыре".equals(word)) return 4;
        if ("пять".equals(word)) return 5;
        if ("шесть".equals(word)) return 6;
        if ("семь".equals(word)) return 7;
        if ("восемь".equals(word)) return 8;
        if ("девять".equals(word)) return 9;
        return null;
    }

    private static Action status() {
        return read("status", Kind.STATUS);
    }

    private static Action read(String family, Kind kind) {
        return new Action(family, kind, 0, 0, 0, 0, false, "", null);
    }

    private static Action write(String family, int property, int area, int intTarget, float floatTarget,
            boolean floatValue, String success) {
        return new Action(family, Kind.WRITE, property, area, intTarget, floatTarget, floatValue, success, null);
    }

    private static Action sequence(String success, Action first, Action... rest) {
        return new Action(first.family, Kind.WRITE, first.property, first.area, first.intTarget,
                first.floatTarget, first.floatValue, success, rest);
    }

    private static boolean has(String text, String phrase) {
        return text.contains(phrase.toLowerCase(Locale.ROOT).replace('ё', 'е'));
    }
}
