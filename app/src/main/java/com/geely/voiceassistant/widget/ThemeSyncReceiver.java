package com.geely.voiceassistant.widget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class ThemeSyncReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !VoiceWidgetTheme.ACTION_THEME_CHANGED.equals(intent.getAction())) {
            return;
        }
        VoiceWidgetProvider.refresh(context);
    }
}
