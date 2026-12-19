package com.geely.voiceassistant.speech;

import android.content.Context;
import android.content.res.AssetManager;

public final class EngineFactory {
    private EngineFactory() {
    }

    public static SpeechEngine create(Context context) {
        return create(context.getAssets());
    }

    public static SpeechEngine create(AssetManager assets) {
        return new SherpaEngine(assets);
    }

    public static SpeechEngine missing(String reason) {
        return new MissingEngine(reason);
    }
}
