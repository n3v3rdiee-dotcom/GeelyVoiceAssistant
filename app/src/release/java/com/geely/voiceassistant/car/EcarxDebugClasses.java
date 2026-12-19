package com.geely.voiceassistant.car;

import android.content.Context;

/** Production builds use only the head unit's framework. */
final class EcarxDebugClasses {
    private EcarxDebugClasses() {
    }

    static Class<?> load(Context context, String name) throws ClassNotFoundException {
        return Class.forName(name);
    }
}
