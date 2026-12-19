package com.geely.voiceassistant.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
    static final String PREFS = "gva_widget";
    static final String KEY_FONT_SP = "font_sp";
    static final String KEY_TITLE_SP = "title_sp";
    static final int DEFAULT_TITLE_SP = 29;
    static final int MIN_TITLE_SP = 16;
    static final int MAX_TITLE_SP = 36;
    static final int DEFAULT_FONT_SP = 22;
    static final int MIN_FONT_SP = 16;
    static final int MAX_FONT_SP = 28;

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

    public static boolean isOnHome(Context context) {
        if (context == null) {
            return false;
        }
        int[] ids = AppWidgetManager.getInstance(context)
                .getAppWidgetIds(new ComponentName(context, VoiceWidgetProvider.class));
        if (ids == null || ids.length == 0) {
            return false;
        }
        VoiceWidgetVisibility.refreshUnderVoice();
        Boolean onScreen = VoiceWidgetVisibility.widgetOnScreen();
        return onScreen != null ? onScreen : VoiceWidgetVisibility.launcherUnderVoice();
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
        for (int widgetId : ids) {
            try {
                manager.updateAppWidget(widgetId, views(app, manager.getAppWidgetOptions(widgetId)));
            } catch (RuntimeException error) {
                android.util.Log.w("GvaWidget", "Widget update failed", error);
            }
        }
    }

    static int fontSp(Context context) {
        return clamp(prefs(context).getInt(KEY_FONT_SP, DEFAULT_FONT_SP), MIN_FONT_SP, MAX_FONT_SP);
    }

    static int titleSp(Context context) {
        return clamp(prefs(context).getInt(KEY_TITLE_SP, DEFAULT_TITLE_SP), MIN_TITLE_SP, MAX_TITLE_SP);
    }

    static int clamp(int size, int min, int max) {
        if (size < min) {
            return min;
        }
        if (size > max) {
            return max;
        }
        return size;
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static RemoteViews views(Context context, Bundle options) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.voice_widget);
        VoiceWidgetTheme theme = VoiceWidgetTheme.resolve(context, options);
        int width = dp(context, optionDp(options, AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 480));
        int height = dp(context, optionDp(options, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 88));
        views.setImageViewBitmap(R.id.voiceWidgetBackground, theme.cardBitmap(context, width, height));
        views.setTextColor(R.id.voiceWidgetTitle, theme.textSecondary);
        views.setTextColor(R.id.voiceWidgetStatus, theme.textPrimary);
        int statusSp = fontSp(context);
        views.setTextViewTextSize(R.id.voiceWidgetTitle, TypedValue.COMPLEX_UNIT_SP, titleSp(context));
        views.setTextViewTextSize(R.id.voiceWidgetStatus, TypedValue.COMPLEX_UNIT_SP, statusSp);
        views.setTextViewText(R.id.voiceWidgetStatus, statusText(context));
        boolean enabled = new SettingsStore(context).assistantEnabled();
        boolean listening = enabled && AssistantState.snapshot().listening;
        views.setViewVisibility(R.id.voiceWidgetMic, listening ? android.view.View.GONE : android.view.View.VISIBLE);
        views.setViewVisibility(R.id.voiceWidgetListen, listening ? android.view.View.VISIBLE : android.view.View.GONE);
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
        return AssistantState.snapshot().widgetLine(settings.wakeEnabled(), settings.wakePhrase());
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
