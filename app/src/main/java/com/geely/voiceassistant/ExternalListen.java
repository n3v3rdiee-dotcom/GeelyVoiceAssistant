package com.geely.voiceassistant;

/** Shared by the public broadcast and activity only. Internal controls stay responsive. */
final class ExternalListen {
    static final ExternalListen INSTANCE = new ExternalListen();
    private long last = -1;

    synchronized boolean accept(long now) {
        if (last >= 0 && now >= last && now - last < 200) return false;
        last = now;
        return true;
    }
}
