package com.geely.voiceassistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Emulator check: feed a phrase without the cabin microphone. */
public final class DebugPhraseReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Actions.DEBUG_PHRASE.equals(intent.getAction())) {
            return;
        }
        if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (!new com.geely.voiceassistant.store.SettingsStore(context).assistantEnabled()) {
            return;
        }
        Intent service = new Intent(context, AssistantService.class);
        service.setAction(AssistantService.ACTION_PHRASE);
        service.putExtra(Actions.EXTRA_PHRASE, intent.getStringExtra(Actions.EXTRA_PHRASE));
        try {
            context.startForegroundService(service);
        } catch (RuntimeException ignored) {
        }
    }
}
