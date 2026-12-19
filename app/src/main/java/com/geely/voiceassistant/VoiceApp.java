package com.geely.voiceassistant;

import android.app.Application;
import android.content.Intent;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;

public final class VoiceApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        VoiceWidgetProvider.setAssistantActive(this, false);
        SettingsStore settings = new SettingsStore(this);
        if (settings.autostart()) {
            AssistantService.startIfAllowed(this);
        }
    }
}
