package com.geely.voiceassistant;

final class ReplyDisplay {
    static final int AUTO = 0, NOTIFICATION = 1, OFF = 3;

    // The former "both" (0) and "popup" (2) settings now share one destination.
    static int mode(int stored) {
        return stored == NOTIFICATION || stored == OFF ? stored : AUTO;
    }

    static boolean widget(boolean allowed, Boolean visible) {
        return allowed && Boolean.TRUE.equals(visible);
    }

    static boolean notification(int mode, boolean spoken) {
        return mode == NOTIFICATION && !spoken;
    }

    static boolean showVisual(int mode, UsageData.Result result, boolean retry) {
        return mode == AUTO && !(retry && result == UsageData.Result.TIMEOUT);
    }

    static int icon(UsageData.Result result) {
        return switch (result) {
            case OK -> R.drawable.ic_command_done;
            case FAILED -> R.drawable.ic_command_failed;
            case UNKNOWN, TIMEOUT -> R.drawable.ic_not_heard;
        };
    }
}
