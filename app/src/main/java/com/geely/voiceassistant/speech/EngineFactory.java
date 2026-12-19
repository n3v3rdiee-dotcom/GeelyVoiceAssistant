package com.geely.voiceassistant.speech;

import android.content.Context;
import com.geely.voiceassistant.store.SettingsStore;

public final class EngineFactory {
    private EngineFactory() {
    }

    public static SpeechEngine create(Context context, SettingsStore settings) {
        if (SettingsStore.ENGINE_VOSK.equals(settings.speechEngine())) {
            return new VoskEngine(context);
        }
        return new SherpaEngine(context.getAssets());
    }

    public static SpeechEngine missing(String reason) {
        return new MissingEngine(reason);
    }
}
