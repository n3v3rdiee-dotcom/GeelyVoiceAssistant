package com.geely.voiceassistant;

/** Full recognized speech is logged only in debug builds. */
public final class SpeechLog {
    private SpeechLog() {
    }

    public static boolean includeText(boolean debugBuild) {
        return debugBuild;
    }

    public static String partial(boolean debugBuild, String text) {
        if (!debugBuild || text == null) {
            return "";
        }
        return text;
    }
}
