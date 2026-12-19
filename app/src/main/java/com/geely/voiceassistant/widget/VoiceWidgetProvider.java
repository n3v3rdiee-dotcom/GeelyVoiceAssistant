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
import com.geely.voiceassistant.ListeningActivity;
import com.geely.voiceassistant.R;
import com.geely.voiceassistant.store.SettingsStore;

/** Atlas home card. The widget only paints state and never opens the microphone. */
public class VoiceWidgetProvider extends AppWidgetProvider {
    static final String PREFS = "gva_widget";
    static final String KEY_ACTIVE = "assistant_active";
    static final String KEY_FONT_SP = "font_sp";
    static final int TITLE_SP = 29;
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
            setAssistantActive(context, false);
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
        if (Boolean.TRUE.equals(onScreen)) {
            return true;
        }
        return VoiceWidgetVisibility.launcherUnderVoice();
    }

    public static boolean isBound(Context context) {
        if (context == null) {
            return false;
        }
        int[] ids = AppWidgetManager.getInstance(context)
                .getAppWidgetIds(new ComponentName(context, VoiceWidgetProvider.class));
        return ids != null && ids.length > 0;
    }

    public static void setAssistantActive(Context context, boolean active) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        prefs(app).edit().putBoolean(KEY_ACTIVE, active).apply();
        refresh(app);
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
            manager.updateAppWidget(widgetId, views(app, manager.getAppWidgetOptions(widgetId)));
        }
    }

    static int fontSp(Context context) {
        int size = prefs(context).getInt(KEY_FONT_SP, DEFAULT_FONT_SP);
        if (size < MIN_FONT_SP) {
            return MIN_FONT_SP;
        }
        if (size > MAX_FONT_SP) {
            return MAX_FONT_SP;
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
        views.setTextViewTextSize(R.id.voiceWidgetTitle, TypedValue.COMPLEX_UNIT_SP, TITLE_SP);
        views.setTextViewTextSize(R.id.voiceWidgetStatus, TypedValue.COMPLEX_UNIT_SP, statusSp);
        views.setTextViewText(R.id.voiceWidgetStatus, statusText(context));
        boolean listening = prefs(context).getBoolean(KEY_ACTIVE, false);
        views.setViewVisibility(R.id.voiceWidgetMic, listening ? android.view.View.GONE : android.view.View.VISIBLE);
        views.setViewVisibility(R.id.voiceWidgetListen, listening ? android.view.View.VISIBLE : android.view.View.GONE);
        Intent intent = new Intent(context, ListeningActivity.class);
        intent.setAction(Actions.LISTEN);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent click = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.voiceWidgetRoot, click);
        return views;
    }

    private static String statusText(Context context) {
        if (prefs(context).getBoolean(KEY_ACTIVE, false)) {
            return context.getString(R.string.voice_widget_listen);
        }
        SettingsStore settings = new SettingsStore(context);
        if (settings.wakeEnabled()) {
            return context.getString(R.string.voice_widget_idle_phrase, settings.wakePhrase());
        }
        return context.getString(R.string.voice_widget_idle_off);
    }

    private static int optionDp(Bundle options, String key, int fallback) {
        if (options == null) {
            return fallback;
        }
        int value = options.getInt(key, 0);
        return value > 0 ? value : fallback;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
