package com.geely.voiceassistant;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.text.TextUtils;

/** Whether this app may read media sessions through notification access. */
public final class NotificationAccess {
    private NotificationAccess() {
    }

    public static boolean enabled(Context context) {
        if (context == null) {
            return false;
        }
        String enabled = Settings.Secure.getString(
                context.getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(enabled)) {
            return false;
        }
        ComponentName self = new ComponentName(context, MediaListenerService.class);
        String flat = self.flattenToString();
        String shortFlat = self.flattenToShortString();
        for (String item : enabled.split(":")) {
            if (flat.equals(item) || shortFlat.equals(item)) {
                return true;
            }
        }
        return false;
    }
}
