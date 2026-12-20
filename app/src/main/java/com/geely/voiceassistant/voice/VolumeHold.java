package com.geely.voiceassistant.voice;

/** Restore only a level actually set by this session. */
final class VolumeHold {
    private int original;
    private int temporary = -1;

    int lower(int level, int minimum) {
        original = level;
        int target = Math.max(Math.max(1, minimum), level / 3);
        temporary = target < level ? target : -1;
        return temporary;
    }

    int release(int current) {
        int target = temporary >= 0 && current == temporary ? original : -1;
        temporary = -1;
        return target;
    }
}
