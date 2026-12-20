package com.geely.voiceassistant.car;

/** Whole percentages and climate values. Never accept a prefix of the amount. */
public final class RussianNumber {
    private static final java.util.regex.Pattern DIGITS = java.util.regex.Pattern.compile("[0-9]{1,3}");
    private static final String[] SMALL = ("ноль один два три четыре пять шесть семь восемь девять "
            + "десять одиннадцать двенадцать тринадцать четырнадцать пятнадцать шестнадцать "
            + "семнадцать восемнадцать девятнадцать").split(" ");
    private static final String[] TENS = "двадцать тридцать сорок пятьдесят шестьдесят семьдесят восемьдесят девяносто".split(" ");

    private RussianNumber() {}

    public static Integer parse(String text) {
        if (DIGITS.matcher(text).matches()) return Integer.valueOf(text);
        if ("сто".equals(text)) return 100;
        int at = text.indexOf(' ');
        if (at < 0) {
            for (int i = 0; i < SMALL.length; i++) {
                if (SMALL[i].equals(text)) return i;
            }
            if (text.equals("одна")) return 1;
            if (text.equals("две")) return 2;
        }
        String tens = at < 0 ? text : text.substring(0, at);
        for (int i = 0; i < TENS.length; i++) {
            if (!TENS[i].equals(tens)) continue;
            int base = (i + 2) * 10;
            if (at < 0) return base;
            String unit = text.substring(at + 1);
            for (int j = 1; j <= 9; j++) {
                if (SMALL[j].equals(unit)) return base + j;
            }
        }
        return null;
    }

    static Integer find(String text) {
        Integer found = null;
        for (String word : text.split(" ")) {
            Integer value = parse(word);
            if (value == null) continue;
            if (found != null) return null;
            found = value;
        }
        return found;
    }
}
