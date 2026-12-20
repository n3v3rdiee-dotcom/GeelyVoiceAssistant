package com.geely.voiceassistant;

import android.app.Application;

public final class VoiceApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try {
            com.geely.voiceassistant.store.BackupImport.recover(this);
        } catch (IllegalStateException failure) {
            // Leave the journal for retry. Do not start voice commands on a mixed configuration.
            android.util.Log.e("GvaImport", "Settings recovery pending", failure);
            new com.geely.voiceassistant.store.SettingsStore(this).setAssistantEnabled(false);
        }
        Diagnostics.init(this);
        com.geely.voiceassistant.voice.SessionAudio.checkInterrupted(this);
    }
}
