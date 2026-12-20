package com.geely.voiceassistant.voice;

/** Restore only a level actually set by this session. */
final class VolumeHold {
    private int original;
    private int temporary = -1;

    int lower(int level, int minimum) {
        return lower(level, minimum, 67);
    }

    int lower(int level, int minimum, int percent) {
        original = level;
        // Match 0.6 at the default and keep the slider monotonic across it.
        int reduced = level * (100 - percent) / 100;
        if (percent <= 67) reduced = Math.max(reduced, level / 3);
        int target = Math.max(Math.max(1, minimum), reduced);
        temporary = target < level ? target : -1;
        return temporary;
    }

    int release(int current) {
        int target = temporary >= 0 && current == temporary ? original : -1;
        temporary = -1;
        return target;
    }
}
