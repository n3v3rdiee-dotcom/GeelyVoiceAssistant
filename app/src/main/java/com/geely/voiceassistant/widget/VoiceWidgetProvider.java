package com.geely.voiceassistant.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import com.geely.voiceassistant.SettingsActivity;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.RemoteViews;
import com.geely.voiceassistant.Actions;
import com.geely.voiceassistant.AssistantState;
import com.geely.voiceassistant.AssistantService;
import com.geely.voiceassistant.R;
import com.geely.voiceassistant.store.SettingsStore;

/** Atlas home card. The widget only paints state and never opens the microphone. */
public class VoiceWidgetProvider extends AppWidgetProvider {
    private static volatile String reply = "";
    private static volatile boolean replySuccess;
    private static int replyIcon;
    private static volatile long expires;

    // Called on the main thread. No reply is stored in widget preferences.
    public static void showReply(Context context, String text, boolean success, int icon) {
        replyIcon = icon;
        replySuccess = success;
        reply = text;
        int seconds = new SettingsStore(context).responseSeconds();
        long duration = seconds == 0 ? 8000 : seconds * 1000L;
        long deadline = android.os.SystemClock.elapsedRealtime() + duration;
        expires = deadline;
        refresh(context);
        Context app = context.getApplicationContext();
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (expires == deadline) clearReply(app);
        }, duration);
    }

    public static void clearReply(Context context) {
        if (reply.isEmpty()) return;
        expires = 0;
        reply = "";
        refresh(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] widgetIds) {
        refresh(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(
            Context context, AppWidgetManager manager, int widgetId, Bundle options) {
        refresh(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (Actions.SESSION_STOP.equals(action)) {
            refresh(context);
            return;
        }
        if (Actions.WAKE_CHANGED.equals(action)
                || VoiceWidgetTheme.ACTION_THEME_CHANGED.equals(action)) {
            refresh(context);
            return;
        }
        super.onReceive(context, intent);
    }

    public static boolean suppressListeningCloud(Context context) {
        if (!isBound(context)) return false;
        Boolean visible = VoiceWidgetVisibility.widgetOnScreen();
        return preferWidget(visible, visible == null && VoiceWidgetVisibility.launcherUnderVoice());
    }

    static boolean preferWidget(Boolean visible, boolean launcherForeground) {
        return visible != null ? visible : launcherForeground;
    }

    public static boolean isBound(Context context) {
        if (context == null) {
            return false;
        }
        int[] ids = AppWidgetManager.getInstance(context)
                .getAppWidgetIds(new ComponentName(context, VoiceWidgetProvider.class));
        return ids != null && ids.length > 0;
    }

    public static void refresh(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(app);
        int[] ids = manager.getAppWidgetIds(new ComponentName(app, VoiceWidgetProvider.class));
        if (ids == null) {
            return;
        }
        if (ids.length == 0) return;
        WidgetStyle style = WidgetPreferences.style(WidgetPreferences.load(app));
        for (int widgetId : ids) {
            try {
                Bundle options = manager.getAppWidgetOptions(widgetId);
                manager.updateAppWidget(widgetId, views(app, options, style, VoiceWidgetTheme.resolve(app, options), false));
            } catch (RuntimeException error) {
                android.util.Log.w("GvaWidget", "Widget update failed", error);
            }
        }
    }

    static RemoteViews views(Context context, Bundle options, WidgetStyle style,
                             VoiceWidgetTheme base, boolean preview) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.voice_widget);
        VoiceWidgetTheme theme = base.styled(style);
        int width = optionDp(options, AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 480);
        int height = optionDp(options, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 88);
        boolean title = style.showTitle(width, height, context.getResources().getConfiguration().fontScale);
        int vertical = dp(context, title ? 3 : 5);
        views.setViewPadding(R.id.voiceWidgetContent, dp(context, 14), vertical, dp(context, 16), vertical);
        views.setImageViewBitmap(R.id.voiceWidgetBackground, theme.cardBitmap(context, dp(context, width), dp(context, height)));
        views.setTextColor(R.id.voiceWidgetTitle, theme.textSecondary);
        views.setTextColor(R.id.voiceWidgetStatus, theme.textPrimary);
        views.setViewVisibility(R.id.voiceWidgetTitle, title ? View.VISIBLE : View.GONE);
        views.setTextViewText(R.id.voiceWidgetTitle, style.title.isEmpty()
                ? context.getString(R.string.voice_widget_title) : style.title);
        views.setTextViewTextSize(R.id.voiceWidgetTitle, TypedValue.COMPLEX_UNIT_SP, style.titleSp);
        views.setTextViewTextSize(R.id.voiceWidgetStatus, TypedValue.COMPLEX_UNIT_SP, style.statusSp);
        String status = statusText(context);
        views.setTextViewText(R.id.voiceWidgetStatus, status);
        SettingsStore settings = new SettingsStore(context);
        boolean showing = !preview && !reply.isEmpty() && status.equals(reply);
        if (showing && settings.colorResults()) {
            views.setTextColor(R.id.voiceWidgetStatus, replySuccess ? 0xFF36CC89 : 0xFFFFA144);
        }
        boolean enabled = settings.assistantEnabled();
        boolean listening = enabled && !showing && AssistantState.snapshot().listening;
        if (showing) {
            android.graphics.drawable.Drawable icon = context.getDrawable(replyIcon).mutate();
            icon.setTint(settings.colorResults() ? (replySuccess ? 0xFF36CC89 : 0xFFFFA144) : theme.textPrimary);
            int size = dp(context, 36);
            android.graphics.Bitmap image = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
            icon.setBounds(0, 0, size, size);
            icon.draw(new android.graphics.Canvas(image));
            views.setImageViewBitmap(R.id.voiceWidgetMic, image);
        } else {
            views.setImageViewResource(R.id.voiceWidgetMic, R.drawable.voice_widget_mic);
        }
        views.setViewVisibility(R.id.voiceWidgetMic, listening ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.voiceWidgetListen, listening ? View.VISIBLE : View.GONE);
        // Keep the same accessible identifier when the microphone is replaced by the dot.
        views.setContentDescription(R.id.voiceWidgetListen, context.getString(R.string.voice_widget_title));
        boolean shortcut = style.showShortcut(width);
        views.setViewVisibility(R.id.voiceWidgetShortcut, shortcut ? View.VISIBLE : View.GONE);
        if (shortcut) {
            int icon;
            String label;
            // A previous shortcut can still be the root of a background task.
            Intent target = new Intent(context, SettingsActivity.class)
                    .setAction(context.getPackageName() + ".widget." + style.shortcut.name())
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            switch (style.shortcut) {
                case GUIDE -> {
                    icon = R.drawable.widget_guide;
                    label = "Что я умею";
                    target.putExtra("section", "guide");
                }
                case HEALTH -> {
                    icon = R.drawable.widget_health;
                    label = "Проверить систему";
                    target.putExtra("section", "health");
                }
                case SETTINGS -> {
                    icon = R.drawable.widget_settings;
                    label = "Настройки";
                }
                default -> throw new IllegalStateException();
            }
            views.setImageViewResource(R.id.voiceWidgetShortcut, icon);
            views.setInt(R.id.voiceWidgetShortcut, "setColorFilter", theme.textPrimary);
            views.setContentDescription(R.id.voiceWidgetShortcut, label);
            if (!preview) {
                views.setOnClickPendingIntent(R.id.voiceWidgetShortcut, PendingIntent.getActivity(
                        context, 100 + style.shortcut.ordinal(), target,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            }
        }
        if (preview) return views;
        // A tap proves the card is visible even without accessibility access.
        PendingIntent click;
        if (enabled) {
            Intent intent = new Intent(context, AssistantService.class);
            intent.setAction(AssistantService.ACTION_WIDGET_LISTEN);
            click = PendingIntent.getForegroundService(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        } else {
            click = PendingIntent.getActivity(
                    context,
                    1,
                    new Intent(context, com.geely.voiceassistant.MainActivity.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }
        views.setOnClickPendingIntent(R.id.voiceWidgetRoot, click);
        return views;
    }

    private static String statusText(Context context) {
        SettingsStore settings = new SettingsStore(context);
        if (!settings.assistantEnabled()) {
            return "Помощник недоступен";
        }
        AssistantState.Snapshot state = AssistantState.snapshot();
        if (!reply.isEmpty()
                && android.os.SystemClock.elapsedRealtime() < expires) return reply;
        return state.widgetLine(settings.wakeEnabled(), settings.wakePhrase());
    }

    private static int optionDp(Bundle options, String key, int fallback) {
        if (options == null) {
            return fallback;
        }
        int value = options.getInt(key, 0);
        return value > 0 ? Math.min(value, 2048) : fallback;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
