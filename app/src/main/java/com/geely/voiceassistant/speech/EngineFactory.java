package com.geely.voiceassistant.speech;

import android.content.Context;

public final class EngineFactory {
    private EngineFactory() {
    }

    public static SpeechEngine create(Context context) {
        return new SherpaEngine(context.getAssets());
    }

    public static SpeechEngine missing(String reason) {
        return new MissingEngine(reason);
    }
}
