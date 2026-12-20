package com.geely.voiceassistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class ListenReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Actions.LISTEN.equals(intent.getAction())) {
            return;
        }
        if (!ExternalListen.INSTANCE.accept(android.os.SystemClock.elapsedRealtime())) return;
        if (!AssistantService.startIfAllowed(context, AssistantService.ACTION_LISTEN)) {
            BootReceiver.prompt(context);
        }
    }
}
