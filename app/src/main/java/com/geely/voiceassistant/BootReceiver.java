package com.geely.voiceassistant;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;
import android.content.Context;
import android.content.Intent;
import com.geely.voiceassistant.store.SettingsStore;

public final class BootReceiver extends BroadcastReceiver {
    private static final int START_PROMPT = 9;

    @Override
    public void onReceive(Context context, Intent intent) {
        SettingsStore settings = new SettingsStore(context);
        if (intent == null || !settings.assistantEnabled() || !settings.autostart()) {
            VoiceWidgetProvider.refresh(context);
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        if (AssistantState.snapshot().recording) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 34 || !AssistantService.startIfAllowed(context, AssistantService.ACTION_BOOT)) {
            prompt(context);
        }
    }

    static void clearPrompt(Context context) {
        context.getSystemService(NotificationManager.class).cancel(START_PROMPT);
    }

    static void prompt(Context context) {
        if (!new SettingsStore(context).assistantEnabled()) {
            clearPrompt(context);
            return;
        }
        String hint = context.getString(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED ? R.string.start_prompt : R.string.permission_prompt);
        AssistantState.noteStartBlocked(hint);
        VoiceWidgetProvider.refresh(context);
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel("voice-start",
                    context.getString(R.string.start_channel), NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent enable = PendingIntent.getActivity(context, START_PROMPT,
                    new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE);
            manager.notify(START_PROMPT, new Notification.Builder(context, "voice-start")
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.notification_channel))
                    .setContentText(hint)
                    .setContentIntent(enable)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(true)
                    .build());
        } catch (RuntimeException error) {
            Log.w("GvaVoice", "start notification unavailable", error);
        }
    }
}
