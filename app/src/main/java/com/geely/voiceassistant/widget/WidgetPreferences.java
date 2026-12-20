package com.geely.voiceassistant.widget;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

final class WidgetPreferences {
    static final String TITLE = "title", TITLE_SP = "title_sp", STATUS_SP = "font_sp",
            THEME = "theme", SHORTCUT = "shortcut", OPACITY = "opacity", RADIUS = "radius",
            COMPACT = "compact";

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("gva_widget", Context.MODE_PRIVATE);
    }

    static Bundle load(Context context) {
        SharedPreferences prefs = prefs(context);
        Bundle values = new Bundle();
        values.putString(TITLE, prefs.getString(TITLE, ""));
        values.putBoolean(COMPACT, prefs.getBoolean(COMPACT, false));
        for (String key : new String[]{TITLE_SP, STATUS_SP, THEME, SHORTCUT, OPACITY, RADIUS}) {
            if (prefs.contains(key)) values.putInt(key, prefs.getInt(key, 0));
        }
        return values;
    }

    static WidgetStyle style(Bundle values) {
        return new WidgetStyle(values.getString(TITLE, ""),
                values.getInt(TITLE_SP, WidgetStyle.TITLE_DEFAULT),
                values.getInt(STATUS_SP, WidgetStyle.STATUS_DEFAULT),
                values.getInt(OPACITY, WidgetStyle.AUTO), values.getInt(RADIUS, WidgetStyle.AUTO),
                values.getInt(THEME), values.getInt(SHORTCUT), values.getBoolean(COMPACT));
    }

    static void save(Context context, WidgetStyle style) {
        prefs(context).edit().putString(TITLE, style.title).putBoolean(COMPACT, style.compact)
                .putInt(TITLE_SP, style.titleSp).putInt(STATUS_SP, style.statusSp)
                .putInt(OPACITY, style.opacity).putInt(RADIUS, style.radius)
                .putInt(THEME, style.theme.ordinal()).putInt(SHORTCUT, style.shortcut.ordinal()).apply();
    }
}
