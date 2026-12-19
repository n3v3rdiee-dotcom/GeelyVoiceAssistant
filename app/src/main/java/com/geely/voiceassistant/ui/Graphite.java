package com.geely.voiceassistant.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Own graphite screens for the portrait cabin. Atlas is not a library here. */
public final class Graphite {
    public static final int BG = 0xFF171717;
    public static final int CARD = 0xFF262626;
    public static final int RAISED = 0xFF333333;
    public static final int TEXT = 0xFFF5F5F5;
    public static final int MUTED = 0xFFD4D4D4;
    public static final int ACCENT = 0xFF7893A0;

    private Graphite() {
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout page(Activity activity, String title) {
        activity.getWindow().getDecorView().setBackgroundColor(BG);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 24);
        column.setPadding(pad, pad, pad, dp(activity, 150));
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(scroll);
        if (title != null) {
            TextView heading = text(activity, title, 24, TEXT, true);
            heading.setPadding(0, 0, 0, dp(activity, 16));
            column.addView(heading);
        }
        return column;
    }

    public static TextView text(Context context, String value, int sp, int color, boolean bold) {
        return text(context, value, (float) sp, color, bold);
    }

    public static TextView text(Context context, String value, float sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(CARD);
        background.setCornerRadius(dp(context, 8));
        card.setBackground(background);
        int pad = dp(context, 16);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(context, 12);
        card.setLayoutParams(params);
        return card;
    }

    public static Button button(Context context, String label, View.OnClickListener click) {
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(TEXT);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        GradientDrawable background = new GradientDrawable();
        background.setColor(RAISED);
        background.setCornerRadius(dp(context, 8));
        button.setBackground(background);
        button.setOnClickListener(click);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 52));
        params.topMargin = dp(context, 8);
        button.setLayoutParams(params);
        return button;
    }

    public static Switch toggle(Context context, String label, boolean checked, CompoundButton.OnCheckedChangeListener listener) {
        Switch view = new Switch(context);
        view.setText(label);
        view.setTextColor(TEXT);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        view.setChecked(checked);
        view.setMinHeight(dp(context, 52));
        view.setOnCheckedChangeListener(listener);
        return view;
    }

    public static TextView row(Context context, String title, String subtitle, View.OnClickListener click) {
        TextView view = text(context, title + (subtitle == null || subtitle.isEmpty() ? "" : "\n" + subtitle), 16, TEXT, false);
        view.setPadding(0, dp(context, 12), 0, dp(context, 12));
        view.setOnClickListener(click);
        return view;
    }
}
