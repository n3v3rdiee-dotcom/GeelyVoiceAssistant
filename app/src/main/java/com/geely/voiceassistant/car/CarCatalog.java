package com.geely.voiceassistant.car;

import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.PhraseCorrect;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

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
        public final boolean preparation;

        Action(String family, Kind kind, int property, int area, int intTarget, float floatTarget,
                boolean floatValue, String success, Action[] then) {
            this(family, kind, property, area, intTarget, floatTarget, floatValue, success, then, 0);
        }

        Action(String family, Kind kind, int property, int area, int intTarget, float floatTarget,
                boolean floatValue, String success, Action[] then, int adjust) {
            this(family, kind, property, area, intTarget, floatTarget, floatValue, success, then, adjust, false);
        }

        private Action(String family, Kind kind, int property, int area, int intTarget, float floatTarget,
                boolean floatValue, String success, Action[] then, int adjust, boolean preparation) {
            this.preparation = preparation;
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
                "сервис дворников", "щетки вверх", "дворники вверх", "выключи сервис дворников"}));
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

    private static final List<String> SPOKEN = java.util.Collections.unmodifiableList(buildPhrases());

    public static List<String> spokenPhrases() {
        return SPOKEN;
    }

    private static List<String> buildPhrases() {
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

    private static final Pattern OTHER_COMMAND = Pattern.compile(
            "(?:позвони|набери|найди|ищи|покажи|расскажи|запусти|проложи|воспроизведи) .+");
    private static final Pattern OPEN_OR_CLOSE = Pattern.compile(
            "(?:открой|открыть|закрой|закрыть|приоткрой) .+");
    private static final Pattern FAN_OFF = Pattern.compile(
            "(?:выключи|отключи|выключить|отключить) (?:обдув|вентилятор)(?: .*)?");
    private static final Pattern VENTILATE = Pattern.compile(
            "проветри(?:ть)? (?:салон|машину)|проветрить|(?:включи )?режим проветривания");
    private static final Pattern WINTER = Pattern.compile(
            "(?:включи )?зимний режим");
    private static final Pattern VERY_COLD = Pattern.compile(
            "(?:мне )?сильно холодно|сильно замерз");
    private static final Pattern COLD = Pattern.compile(
            "мне холодно|холодно|замерз|согрей(?: меня)?");
    private static final Pattern DEFROST = Pattern.compile(
            "разморозка|(?:включи|выключи|отключи) разморозку");
    private static final Pattern VERY_HOT = Pattern.compile(
            "(?:мне )?сильно жарко");
    private static final Pattern SUMMER = Pattern.compile(
            "(?:включи )?летний режим");
    private static final Pattern ALL_HEATING_OFF = Pattern.compile(
            "(?:выключи|отключи) все (?:подогревы|обогревы|вентиляции)");
    private static final Pattern WINDOW_VERB = Pattern.compile(
            "(?:открой|открыть|закрой|закрыть) .+");
    private static final Pattern SUNSHADE = Pattern.compile(
            "шторку|панораму|шторку панорамы");
    private static final Pattern WINDOW_TARGET = Pattern.compile(
            "все окна|окно (?:водителя|пассажира)|(?:(?:заднее|переднее) )?(?:(?:правое|левое) )?окно");
    private static final Pattern DRIVE_MODE = Pattern.compile(
            "(?:(?:включи |выбери )?режим )?(?:спорт плюс|спортплюс|спорт|комфорт|эконом|эко|бездорожье|смарт|интеллект|адаптивный|пауэр|форсаж|мощность|снег|песок|грязь|камни|скалы)");
    private static final Pattern AIR_CONDITIONING = Pattern.compile(
            "(?:включи|выключи|отключи|включить|выключить|отключить) (?:кондиционер|кондер|климат)");
    private static final Pattern WIPERS = Pattern.compile(
            "(?:(?:(?:включи|выключи|отключи) )?сервис(?:ный режим)? |верни |опусти |подними )"
                + "(?:задней |задние |задний |передние )?(?:щетки|щеток|щетку|дворники|дворников|дворник)");

    /** Check the whole utterance before splitting, so a later cancellation is not lost. */
    public static boolean uncertain(String text) {
        for (String word : text.split(" ")) {
            switch (word) {
                case "не": case "нет": case "нельзя": case "отмена": case "перестань":
                case "запрещаю": case "отмени": case "или": case "либо": case "ли":
                case "как": case "зачем": case "почему": case "если": case "передумал":
                case "передумала": return true;
            }
        }
        return false;
    }

    private static boolean ambiguous(String text) {
        if (uncertain(text)) return true;
        boolean action = false;
        for (String word : text.split(" ")) {
            switch (word) {
                case "включи": case "выключи": case "отключи": case "открой": case "закрой":
                case "включить": case "выключить": case "отключить": case "открыть": case "закрыть":
                    if (action) return true;
                    action = true;
                    break;
                default: break;
            }
        }
        return false;
    }

    public static Action match(String phrase, SettingsStore settings) {
        if (phrase == null || phrase.length() > 512) return null;
        String text = CarSynonyms.apply(PhraseCorrect.fix(phrase));
        if (text.isEmpty() || text.length() > 240 || ambiguous(text)) {
            return null;
        }
        if (OTHER_COMMAND.matcher(text).matches()) {
            return null;
        }
        if ((text.contains("лев") && text.contains("прав"))
                || (text.contains("передн") && text.contains("задн"))
                || (text.contains("водител") && text.contains("пассажир"))) return null;
        boolean off = text.contains("выключи") || text.contains("отключи") || text.contains("выключить")
                || text.contains("отключить");
        Action combined = combined(text, settings);
        if (combined != null) {
            return combined;
        }
        if (OPEN_OR_CLOSE.matcher(text).matches()) {
            return windows(text, settings);
        }
        if (text.contains("за бортом") || text.contains("на улице") || text.contains("снаружи")
                || text.contains("внешняя")) {
            return read("status", Kind.OUTSIDE);
        }
        if (text.contains("состояние окон") || text.contains("какие окна")) {
            return read("windows", Kind.WINDOWS);
        }
        if (text.contains("какая температура") || text.contains("температура салона")
                || text.contains("сколько топлива") || text.contains("сколько бензина")
                || text.contains("сколько осталось") || text.contains("уровень топлива")
                || text.contains("уровень бензина") || text.contains("запас хода")
                || text.contains("сколько проеду") || text.contains("сколько километров")
                || text.contains("хватит бензина") || text.contains("хватит топлива")
                || text.contains("состояние машины")) {
            return status();
        }
        if (windshieldHeatPhrase(text)) {
            int heat = windshieldHeatId(settings);
            if (off) {
                return write("glass", heat, 0, 0, 0, false, "Подогрев лобового выключен");
            }
            return write("glass", heat, 0, 1, 0, false, "Подогрев лобового включён");
        }
        if ((text.contains("задн") && text.contains("стекл")) && (text.contains("подогрев") || text.contains("обогрев")
                || text.contains("подогрей") || text.contains("обогрей") || text.contains("размороз"))) {
            if (off) {
                return write("glass", CarIds.DEFROST_REAR, 0, 0, 0, false, "Подогрев заднего стекла выключен");
            }
            return write("glass", CarIds.DEFROST_REAR, 0, 1, 0, false, "Подогрев заднего стекла включён");
        }
        if (text.contains("зеркал") && (text.contains("подогрев") || text.contains("обогрев")
                || text.contains("подогрей") || text.contains("обогрей"))) {
            if (off) {
                return write("glass", CarIds.DEFROST_REAR, 0, 0, 0, false, "Подогрев зеркал выключен");
            }
            return write("glass", CarIds.DEFROST_REAR, 0, 1, 0, false, "Подогрев зеркал включён");
        }
        if (text.contains("максимальный обдув") || text.contains("максимальн обдув")) {
            if (off) {
                return write("direction", CarIds.DEFROST_FRONT, CarIds.ZONE_ALL, 0, 0, false,
                        "Максимальный обдув стекла выключен");
            }
            return write("direction", CarIds.DEFROST_FRONT, CarIds.ZONE_ALL, 1, 0, false,
                    "Максимальный обдув стекла");
        }
        if (text.endsWith("теплее") || text.endsWith("холоднее")) {
            var delta = RELATIVE.matcher(text);
            if (delta.matches()) {
                int step = RussianNumber.parse(delta.group(1)) * (text.endsWith("теплее") ? 1 : -1);
                return stepTemp(step, "Изменяю температуру на " + Math.abs(step));
            }
            if (text.contains("градус") || text.contains("на ") || RussianNumber.find(text) != null) return null;
        }
        if (text.contains("температур") || text.contains("градус") || text.contains("климат")) {
            var amount = DEGREES.matcher(text);
            if (amount.matches()) {
                Integer whole = RussianNumber.parse(amount.group(1));
                if (whole != null && whole >= 16 && whole <= 28) {
                    if (amount.group(2) == null) return temperature(whole, "Ставлю температуру " + whole);
                    if (whole < 28) return write("temp", CarIds.TEMP, CarIds.ZONE_DRIVER, 0, whole + 0.5f,
                            true, "Ставлю температуру " + whole + " с половиной");
                }
            }
        }
        if (text.startsWith("климат ") && RussianNumber.find(text) != null) return null;
        if (text.contains("сделай теплее") || text.contains("теплее") || text.contains("прибавь температуру")) {
            return stepTemp(1, "Ставлю температуру выше");
        }
        if (text.contains("сделай холоднее") || text.contains("холоднее") || text.contains("убавь температуру")) {
            return stepTemp(-1, "Ставлю температуру ниже");
        }
        if (text.equals("включи обдув") || text.equals("включи вентилятор")) {
            return write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1, 0, false, "Обдув включён");
        }
        if (off && FAN_OFF.matcher(text).matches()) {
            return write("fan", CarIds.FAN_SPEED, 0, 0, 0, false, "Обдув выключен");
        }
        Integer fan = fanLevel(text);
        if (fan != null) {
            return write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + fan - 1, 0, false,
                    "Вентилятор " + fan);
        }
        if (text.contains("вентилятор сильнее") || text.contains("прибавь вентилятор") || text.contains("прибавь обдув")) {
            return write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + 4, 0, false, "Усиливаю обдув");
        }
        if (text.contains("вентилятор слабее") || text.contains("убавь вентилятор") || text.contains("убавь обдув")) {
            return write("fan", CarIds.FAN_SPEED, 0, 0, 0, false, "Ослабляю обдув");
        }
        Action direction = direction(text);
        if (direction != null) {
            return direction;
        }
        if (text.equals("свежий воздух") || text.contains("рециркуляц") || text.contains("циркуляц")) {
            if (off || text.contains("свеж")) {
                int outside = "monjaro".equals(model(settings)) ? 0 : CarIds.CIRCULATION_OUTSIDE;
                return write("climate", CarIds.CIRCULATION, 0, outside, 0, false,
                        "Приток свежего воздуха");
            }
            return write("climate", CarIds.CIRCULATION, 0, CarIds.CIRCULATION_INNER, 0, false,
                    "Рециркуляция включена");
        }
        if (text.contains("кондиционер эко") || text.contains("кондиционер эконом") || text.contains("кондер эко")) {
            if (off) {
                return write("climate", CarIds.ECO, 0, 0, 0, false, "Эко-кондиционер выключен");
            }
            return write("climate", CarIds.ECO, 0, 1, 0, false, "Эко-кондиционер включён");
        }
        if (text.contains("климат авто") || text.contains("авто режим") || text.contains("авторежим")) {
            int zone = "monjaro".equals(model(settings)) ? CarIds.ZONE_ALL : CarIds.ZONE_DRIVER;
            if (off || text.contains("ручн")) {
                return write("climate", CarIds.AUTO, zone, 0, 0, false, "Авто-режим выключен");
            }
            return write("climate", CarIds.AUTO, zone, 1, 0, false, "Авто-режим включён");
        }
        if (text.contains("кондиционер максимум") || text.contains("максимальный кондиционер")) {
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
        if (text.contains("подогрев руля") || text.contains("обогрев руля") || text.contains("подогрей руль") || text.contains("обогрей руль")) {
            if (off) {
                return write("seats", CarIds.STEERING_HEAT, 0, 0, 0, false, "Подогрев руля выключен");
            }
            int level = level(text);
            if (level < 1) return null;
            int value = level == 2 ? CarIds.STEERING_HEAT_2 : level == 3 ? CarIds.STEERING_HEAT_3
                    : CarIds.STEERING_HEAT_1;
            return write("seats", CarIds.STEERING_HEAT, 0, value, 0, false, "Грею руль");
        }
        if (text.equals("сложи зеркала") || text.equals("сложить зеркала")) {
            return write("mirrors", CarIds.FOLD_MIRROR, 0, 1, 0, false, "Складываю зеркала");
        }
        if (text.equals("разложи зеркала") || text.equals("разложить зеркала")) {
            return write("mirrors", CarIds.FOLD_MIRROR, 0, 0, 0, false, "Раскладываю зеркала");
        }
        if (wiperPhrase(text)) {
            boolean rear = text.contains("задн");
            boolean turningOff = off || text.contains("опусти") || text.contains("верни") || text.contains("вернуть");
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
        if (text.equals("подготовь машину") || text.equals("приготовь машину")) {
            return write("prepare", CarIds.AC, 0, 1, 0, false, "Готовлю климат");
        }
        if (text.contains("подсветк")) {
            int property = "monjaro".equals(model(settings)) ? CarIds.AMBIENCE_MONJARO : CarIds.AMBIENCE;
            if (off) {
                return write("ambience", property, 0, 0, 0, false, "Подсветка выключена");
            }
            return write("ambience", property, 0, 1, 0, false, "Подсветка включена");
        }
        if (text.contains("яркост")) {
            int value = text.contains("минимум") ? 0 : text.contains("максимум") ? 15 : 8;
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
        if (VENTILATE.matcher(text).matches()) {
            return preparation("Проветриваю салон",
                    window(CarIds.WINDOW_ROW_1_LEFT, 50),
                    window(CarIds.WINDOW_ROW_1_RIGHT, 50),
                    window(CarIds.WINDOW_ROW_2_LEFT, 50),
                    window(CarIds.WINDOW_ROW_2_RIGHT, 50),
                    window(CarIds.ZONE_SUNROOF, 100),
                    write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + 8, 0, false, ""));
        }
        if (text.equals("закрой все")) {
            return sequence("Закрываю окна, люк и шторку",
                    window(CarIds.WINDOW_ROW_1_LEFT, 0),
                    window(CarIds.WINDOW_ROW_1_RIGHT, 0),
                    window(CarIds.WINDOW_ROW_2_LEFT, 0),
                    window(CarIds.WINDOW_ROW_2_RIGHT, 0),
                    window(CarIds.ZONE_SUNROOF, 0),
                    window(sunshadeZone(settings), 0));
        }
        if (WINTER.matcher(text).matches()) {
            return preparation("Зимний режим",
                    temperature(24, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, CarIds.SEAT_HEAT_2, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, CarIds.STEERING_HEAT_2, 0, false, ""));
        }
        if (VERY_COLD.matcher(text).matches()) {
            return preparation("Грею сильнее",
                    temperature(28, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, CarIds.SEAT_HEAT_3, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, CarIds.STEERING_HEAT_3, 0, false, ""),
                    blow(CarIds.BLOWING_FACE_LEG, ""));
        }
        if (COLD.matcher(text).matches()) {
            return preparation("Согреваю",
                    temperature(24, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, CarIds.SEAT_HEAT_2, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, CarIds.STEERING_HEAT_2, 0, false, ""));
        }
        if (DEFROST.matcher(text).matches()) {
            boolean enable = text.equals("разморозка") || text.startsWith("включи ");
            return sequence(enable ? "Включаю разморозку" : "Выключаю разморозку",
                    write("glass", windshieldHeatId(settings), 0, enable ? 1 : 0, 0, false, ""),
                    write("glass", CarIds.DEFROST_REAR, 0, enable ? 1 : 0, 0, false, ""));
        }
        if (VERY_HOT.matcher(text).matches()) {
            return preparation("Охлаждаю сильнее",
                    write("climate", CarIds.AC_MAX, 0, 1, 0, false, ""),
                    write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, CarIds.SEAT_VENT_1 + 2, 0, false, ""));
        }
        if (text.equals("мне жарко") || text.equals("жарко")) {
            return preparation("Охлаждаю",
                    temperature(19, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, 0, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, 0, 0, false, ""),
                    write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, CarIds.SEAT_VENT_1, 0, false, ""),
                    write("fan", CarIds.FAN_SPEED, 0, CarIds.FAN_LEVEL_1 + 4, 0, false, ""));
        }
        if (SUMMER.matcher(text).matches()) {
            return preparation("Летний режим",
                    temperature(20, ""),
                    write("climate", CarIds.AC, 0, 1, 0, false, ""),
                    write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, CarIds.SEAT_VENT_1 + 1, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, 0, 0, false, ""),
                    write("seats", CarIds.STEERING_HEAT, 0, 0, 0, false, ""),
                    window(sunshadeZone(settings), 100));
        }
        if (ALL_HEATING_OFF.matcher(text).matches()) {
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
        boolean face = text.contains("лицо");
        boolean legs = text.contains("ног");
        boolean glass = text.contains("стекл") || text.contains("лобов");
        boolean blow = text.contains("обдув") || text.contains("воздух");
        if (!blow && !(face || legs || glass)) {
            return null;
        }
        if (!blow && !text.contains("воздух")) {
            return null;
        }
        if (face && legs && glass) {
            return blow(CarIds.BLOWING_ALL, "Воздух везде");
        }
        if (text.contains("везде") || text.contains("всюду")) {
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
        boolean vent = text.contains("вентиляц") || text.contains("обдув сиден");
        boolean heat = text.contains("сиден") || text.contains("подогрей сиденье")
                || ((text.contains("водител") || text.contains("пассажир") || text.contains("задн")
                || text.contains("передн"))
                && (text.contains("подогрев") || text.contains("обогрев")));
        if (!vent && !heat) {
            return null;
        }
        int chosen = level(text);
        if (chosen < 1) return null;
        int heatValue = off ? 0 : chosen == 2 ? CarIds.SEAT_HEAT_2 : chosen == 3 ? CarIds.SEAT_HEAT_3
                : CarIds.SEAT_HEAT_1;
        int ventValue = off ? 0 : CarIds.SEAT_VENT_1 + Math.max(0, chosen - 1);
        boolean row = !text.contains("водител") && !text.contains("пассажир") && !text.contains("лев") && !text.contains("прав");
        if (row && text.contains("передн")) {
            if (vent) {
                return sequence(off ? "Вентиляция передних сидений выключена" : "Вентиляция передних сидений",
                        write("seats", CarIds.SEAT_VENT, CarIds.ZONE_DRIVER, ventValue, 0, false, ""),
                        write("seats", CarIds.SEAT_VENT, CarIds.ZONE_PASSENGER, ventValue, 0, false, ""));
            }
            return sequence(off ? "Подогрев передних сидений выключен" : "Грею передние сиденья",
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_DRIVER, heatValue, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_PASSENGER, heatValue, 0, false, ""));
        }
        if (row && text.contains("задн")) {
            return sequence(off ? "Подогрев задних сидений выключен" : "Грею задние сиденья",
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_REAR_LEFT, heatValue, 0, false, ""),
                    write("seats", CarIds.SEAT_HEAT, CarIds.ZONE_REAR_RIGHT, heatValue, 0, false, ""));
        }
        int zone = CarIds.ZONE_DRIVER;
        if (text.contains("пассажир")) {
            zone = CarIds.ZONE_PASSENGER;
        } else if (text.contains("задн") && text.contains("прав")) {
            zone = CarIds.ZONE_REAR_RIGHT;
        } else if (text.contains("задн")) {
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
        boolean close = text.startsWith("закр");
        if (text.equals("приоткрой люк") || text.equals("открой люк на проветривание")) {
            int zone = "monjaro".equals(model(settings)) ? 0 : CarIds.ZONE_SUNROOF;
            return write("windows", CarIds.SUNROOF_TILT, zone, 1, 0, false, "Люк на проветривание");
        }
        if (!WINDOW_VERB.matcher(text).matches()) {
            return null;
        }
        String target = text.substring(text.indexOf(' ') + 1);
        if (target.equals("багажник") || target.equals("крышку багажника")) {
            return write("windows", CarIds.DOOR, CarIds.ZONE_TRUNK, close ? 0 : 1, 0, false,
                    close ? "Закрываю багажник" : "Открываю багажник");
        }
        int position = close ? 0 : 100;
        int at = target.indexOf(" на ");
        if (at >= 0) {
            if (close) return null;
            String amount = target.substring(at + 4).replaceFirst(" процент(?:а|ов)?$", "");
            Integer percent = amount.equals("половину") ? Integer.valueOf(50) : RussianNumber.parse(amount);
            if (percent == null || percent < 1 || percent > 100) return null;
            position = percent;
            target = target.substring(0, at);
        }
        if (target.equals("люк") || target.equals("крышу")) {
            return window(CarIds.ZONE_SUNROOF, position, close ? "Закрываю люк" : "Открываю люк");
        }
        if (SUNSHADE.matcher(target).matches()) {
            return window(sunshadeZone(settings), position, close ? "Закрываю шторку" : "Открываю шторку");
        }
        if (!WINDOW_TARGET.matcher(target).matches()) {
            return null;
        }
        if (target.equals("все окна")) {
            return sequence(close ? "Закрываю все окна" : "Открываю все окна",
                    window(CarIds.WINDOW_ROW_1_LEFT, position),
                    window(CarIds.WINDOW_ROW_1_RIGHT, position),
                    window(CarIds.WINDOW_ROW_2_LEFT, position),
                    window(CarIds.WINDOW_ROW_2_RIGHT, position));
        }
        int zone = CarIds.WINDOW_ROW_1_LEFT;
        if (text.contains("пассажир") || text.contains("правое окно") || text.contains("прав")) {
            zone = CarIds.WINDOW_ROW_1_RIGHT;
        }
        if (text.contains("задн") && text.contains("лев")) {
            zone = CarIds.WINDOW_ROW_2_LEFT;
        } else if (text.contains("задн")) {
            zone = CarIds.WINDOW_ROW_2_RIGHT;
        } else if (text.contains("левое окно") || text.contains("водител")) {
            zone = CarIds.WINDOW_ROW_1_LEFT;
        }
        return window(zone, position, close ? "Закрываю окно" : "Открываю окно");
    }

    private static Action drive(String text) {
        if (!DRIVE_MODE.matcher(text).matches()) {
            return null;
        }
        if (text.endsWith("спорт")) {
            return write("drive", CarIds.DRIVE_MODE, 0, CarIds.DRIVE_SPORT, 0, false, "Режим спорт");
        }
        if (text.endsWith("комфорт")) {
            return write("drive", CarIds.DRIVE_MODE, 0, CarIds.DRIVE_COMFORT, 0, false, "Режим комфорт");
        }
        Integer mode = null;
        String label = null;
        if (text.contains("спорт плюс") || text.contains("спортплюс")) {
            mode = CarIds.DRIVE_SPORT_PLUS;
            label = "Спорт плюс";
        } else if (text.contains("эконом") || text.endsWith("эко")) {
            mode = CarIds.DRIVE_ECO;
            label = "Эконом";
        } else if (text.contains("бездорож")) {
            mode = CarIds.DRIVE_OFFROAD;
            label = "Бездорожье";
        } else if (text.contains("смарт") || text.contains("интеллект") || text.contains("адаптив")) {
            mode = CarIds.DRIVE_ADAPTIVE;
            label = "Интеллектуальный режим";
        } else if (text.contains("пауэр") || text.contains("форсаж") || text.contains("мощност")) {
            mode = CarIds.DRIVE_POWER;
            label = "Мощность";
        } else if (text.contains("снег")) {
            mode = CarIds.DRIVE_SNOW;
            label = "Снег";
        } else if (text.contains("песок")) {
            mode = CarIds.DRIVE_SAND;
            label = "Песок";
        } else if (text.contains("гряз")) {
            mode = CarIds.DRIVE_MUD;
            label = "Грязь";
        } else if (text.contains("камн") || text.contains("скал")) {
            mode = CarIds.DRIVE_ROCK;
            label = "Камни";
        }
        if (mode == null) {
            return null;
        }
        return write("drive", CarIds.DRIVE_MODE, 0, mode, 0, false, label);
    }

    private static Action lights(String text, boolean off) {
        if (text.contains("свет в салоне") || text.contains("свет водителя") || text.contains("весь свет")
                || text.contains("салонный свет")) {
            int value = off ? 0 : 1;
            return sequence(off ? "Свет в салоне выключен" : "Свет в салоне включён",
                    write("lights", CarIds.READING_LIGHT, CarIds.ZONE_DRIVER, value, 0, false, ""),
                    write("lights", CarIds.READING_LIGHT, CarIds.ZONE_PASSENGER, value, 0, false, ""),
                    write("lights", CarIds.READING_LIGHT, CarIds.ZONE_REAR_LEFT, value, 0, false, ""),
                    write("lights", CarIds.READING_LIGHT, CarIds.ZONE_REAR_RIGHT, value, 0, false, ""));
        }
        if (text.contains("габарит") || text.contains("позицион")) {
            return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, off ? 0 : CarIds.LIGHT_PARK, 0, false,
                    off ? "Габариты выключены" : "Габариты");
        }
        if (!off && (text.contains("автоматический свет") || text.contains("авто свет") || text.contains("свет авто"))) {
            return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, CarIds.LIGHT_AUTO, 0, false,
                    "Автоматический свет");
        }
        if (text.contains("ближний свет") || text.contains("включи фары")) {
            if (off) {
                return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, 0, 0, false, "Фары выключены");
            }
            return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, CarIds.LIGHT_LOW, 0, false, "Ближний свет");
        }
        if (text.contains("выключи фары") || text.contains("отключи фары") || text.contains("выключи внешн")) {
            return write("lights", CarIds.EXTERIOR_LIGHT, CarIds.ZONE_ALL, 0, 0, false, "Фары выключены");
        }
        return null;
    }

    private static boolean windshieldHeatPhrase(String text) {
        if (text.contains("обдув") || text.contains("задн")) {
            return false;
        }
        boolean glass = text.contains("лобов") || text.contains("лобовое") || text.contains("стекл");
        boolean heat = text.contains("подогрев") || text.contains("обогрев") || text.contains("подогрей")
                || text.contains("обогрей") || text.contains("размороз") || text.contains("электро лоб");
        return glass && heat || text.contains("электро лоб") || text.contains("электро лобовое");
    }

    private static boolean climatePowerPhrase(String text) {
        return text.contains("климат контроль") || text.contains("климат-контроль") || text.contains("печку")
                || text.contains("печка");
    }

    private static boolean acPhrase(String text) {
        return AIR_CONDITIONING.matcher(text).matches();
    }

    private static boolean wiperPhrase(String text) {
        return WIPERS.matcher(text).matches();
    }

    private static final Pattern FAN_ORDINAL = Pattern.compile(
            "(?:поставь |включи )?вентилятор на (первую|вторую|третью|четвертую|пятую|шестую|седьмую|восьмую|девятую) скорость");
    private static final Pattern RELATIVE = Pattern.compile(
            "(?:сделай )?на (один|два|три|[123]) градус(?:а)? (теплее|холоднее)");
    private static final Pattern DEGREES = Pattern.compile(
            "(?:(?:поставь|установи|сделай) )?(?:(?:температур[ау]|климат)(?: на)? )?(.+?)( с половиной)?(?: градус(?:а|ов)?)?");

    private static Integer fanLevel(String text) {
        if (text.endsWith(" скорость")) {
            var m = FAN_ORDINAL.matcher(text);
            if (m.matches()) return switch (m.group(1)) {
                case "первую" -> 1;
                case "вторую" -> 2;
                case "третью" -> 3;
                case "четвертую" -> 4;
                case "пятую" -> 5;
                case "шестую" -> 6;
                case "седьмую" -> 7;
                case "восьмую" -> 8;
                default -> 9;
            };
        }
        if (!(text.contains("вентилятор") || text.contains("обдув"))) {
            return null;
        }
        if (text.contains("сильнее") || text.contains("слабее") || text.contains("прибавь") || text.contains("убавь")) {
            return null;
        }
        if (text.contains("мягк") || text.contains("тих")) {
            return 2;
        }
        if (text.contains("умерен")) {
            return 4;
        }
        if (text.contains("средн")) {
            return 5;
        }
        if (text.contains("повышен")) {
            return 7;
        }
        if (text.contains("сильн") || text.contains("интенсив")) {
            return 8;
        }
        Integer number = firstNumber(text);
        if (number != null && number >= 1 && number <= 9) {
            return number;
        }
        return null;
    }

    private static int level(String text) {
        int selected = 0;
        for (String token : text.split(" ")) {
            Integer number = RussianNumber.parse(token);
            int value = number != null ? number : switch (token) {
                case "первый", "первом" -> 1;
                case "второй", "втором" -> 2;
                case "третий", "третьем" -> 3;
                default -> token.contains("сильн") ? 3 : token.contains("средн") ? 2 : -1;
            };
            if (value < 0) {
                if (Character.isDigit(token.charAt(0))) return 0;
                continue;
            }
            if (selected != 0 || value < 1 || value > 3) return 0;
            selected = value;
        }
        if (selected == 0 && text.contains("уров")) return 0;
        return selected == 0 ? 1 : selected;
    }

    private static Integer firstNumber(String text) {
        return RussianNumber.find(text);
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

    private static Action preparation(String success, Action first, Action... rest) {
        return new Action(first.family, Kind.WRITE, first.property, first.area, first.intTarget,
                first.floatTarget, first.floatValue, success, rest, 0, true);
    }

    private static Action sequence(String success, Action first, Action... rest) {
        return new Action(first.family, Kind.WRITE, first.property, first.area, first.intTarget,
                first.floatTarget, first.floatValue, success, rest);
    }
}
