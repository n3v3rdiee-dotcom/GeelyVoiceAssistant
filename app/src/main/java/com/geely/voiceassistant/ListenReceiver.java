package com.geely.voiceassistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public final class ListenReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Actions.LISTEN.equals(intent.getAction())) {
            return;
        }
        Intent launch = new Intent(context, ListeningActivity.class);
        launch.setAction(Actions.LISTEN);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(launch);
        } catch (RuntimeException error) {
            Log.w("GvaListen", "background activity start blocked", error);
            Intent service = new Intent(context, AssistantService.class);
            service.setAction(AssistantService.ACTION_LISTEN);
            context.startForegroundService(service);
        }
    }
}
