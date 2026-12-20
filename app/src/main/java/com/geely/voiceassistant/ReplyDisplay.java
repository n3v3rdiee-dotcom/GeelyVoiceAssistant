package com.geely.voiceassistant;

final class ReplyDisplay {
    static boolean popup(int mode) { return mode == 0 || mode == 2; }
    static boolean notification(int mode, boolean spoken) {
        return !spoken && (mode == 0 || mode == 1);
    }
}
