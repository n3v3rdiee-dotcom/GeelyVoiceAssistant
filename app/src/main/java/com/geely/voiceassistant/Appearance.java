package com.geely.voiceassistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;

/** Local screen preferences never change the Atlas widget, listening overlay or speech settings. */
final class Appearance {
    private static final int[] COLORS = {0xff9fc4ed, 0xff88d6bc, 0xffefbd87};
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("screen_appearance", Context.MODE_PRIVATE);
    }
    static int selected(Context context) {
        int index = prefs(context).getInt("accent", 0);
        return index >= 0 && index < COLORS.length ? index : 0;
    }
    static int accent(Context context) {
        return COLORS[selected(context)];
    }
    static boolean large(Context context) {
        return prefs(context).getBoolean("large", false);
    }
    static void applyScale(Context context, Configuration configuration) {
        if (large(context)) configuration.fontScale *= 1.15f;
    }
    static void save(Context context, int index, boolean large) {
        prefs(context).edit().putInt("accent", index).putBoolean("large", large).apply();
    }
    static GradientDrawable surface(Context context, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(com.geely.voiceassistant.ui.Graphite.dp(context, radius));
        shape.setColor(color);
        return shape;
    }
}
