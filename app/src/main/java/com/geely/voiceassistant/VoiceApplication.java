package com.geely.voiceassistant;

import android.app.Application;

public final class VoiceApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Diagnostics.init(this);
    }
}
