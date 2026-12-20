package com.geely.voiceassistant;

import android.content.Context;
import com.geely.voiceassistant.ui.Graphite;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;
import com.geely.voiceassistant.store.SettingsStore;

/** Result only. A custom overlay never receives input or takes focus from the projection. */
final class CommandPopup {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Toast current;
    private static Runnable dismiss;

    static int color(boolean success) { return success ? 0xFF38DC93 : 0xFFFFAA50; }

    static boolean visible() { return dismiss != null; }

    static void clear() {
        if (dismiss != null) {
            MAIN.removeCallbacks(dismiss);
            dismiss.run();
            dismiss = null;
        }
    }

    static void showStarting(Context app, String text, SettingsStore settings, boolean success, int icon) {
        int seconds = settings.responseSeconds();
        if (Settings.canDrawOverlays(app)) {
            try {
                showOverlay(app, text, settings, success, seconds, icon);
                return;
            } catch (RuntimeException denied) {
                // Permission can change between the check and adding the window.
            }
        }
        String prefix = icon == R.drawable.ic_not_heard ? "?  " : success ? "✓  " : "!  ";
        current = Toast.makeText(app, prefix + text, Toast.LENGTH_LONG);
        current.show();
        dismiss = () -> {
            current.cancel();
            current = null;
            dismiss = null;
        };
        MAIN.postDelayed(dismiss, seconds == 0 ? 3500L : Math.min(3500L, seconds * 1000L));
    }

    static GradientDrawable background(Context app, SettingsStore settings, int scale) {
        var prefs = settings.raw();
        int color = switch (prefs.getInt("cloud_color", 0)) {
            case 1 -> 0xFF153958;
            case 2 -> 0xFF10493F;
            default -> 0xFF262626;
        };
        GradientDrawable background = new GradientDrawable();
        background.setColor((color & 0xFFFFFF) | ((settings.cloudOpacity() * 255 / 100) << 24));
        background.setCornerRadius(Graphite.dp(app, prefs.getBoolean("cloud_square", false) ? 6 : 22) * scale / 100f);
        return background;
    }

    private static void showOverlay(Context app, String text, SettingsStore settings, boolean success, int seconds, int icon) {
        WindowManager wm = app.getSystemService(WindowManager.class);
        TextView view = new TextView(app);
        int scale = settings.islandScalePercent();
        int pad = Graphite.dp(app, 12) * scale / 100;
        view.setText(text);
        view.setMaxLines(4);
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
        view.setMaxWidth((int) (app.getResources().getDisplayMetrics().widthPixels * 0.8));
        view.setTextSize(17 * scale / 100f);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(pad * 3 / 2, pad, pad * 3 / 2, pad);
        int tint = settings.colorResults() ? color(success) : 0xFFFFFFFF;
        view.setTextColor(tint);
        var mark = app.getDrawable(icon).mutate();
        mark.setTint(tint);
        mark.setBounds(0, 0, 2 * pad, 2 * pad);
        view.setCompoundDrawablesRelative(mark, null, null, null);
        view.setCompoundDrawablePadding(pad);
        view.setBackground(background(app, settings, scale));
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        int position = settings.raw().getInt("cloud_position", 0);
        params.gravity = position == 0 ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL
                | (position == 1 ? Gravity.TOP : Gravity.BOTTOM);
        if (position != 0) params.y = Graphite.dp(app, position == 1 ? 56 : 144);
        wm.addView(view, params);
        dismiss = () -> {
            try { wm.removeViewImmediate(view); } catch (IllegalArgumentException ignored) { }
            dismiss = null;
        };
        MAIN.postDelayed(dismiss, seconds == 0 ? 3500L : seconds * 1000L);
    }
}
