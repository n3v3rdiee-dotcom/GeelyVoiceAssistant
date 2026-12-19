package com.geely.voiceassistant.widget;

/** Drops accessibility window scans that arrive inside the quiet gap. */
public final class ScanDebounce {
    public static final long DEFAULT_GAP_MS = 300;

    private final long gapMs;
    private long lastMs = Long.MIN_VALUE;

    public ScanDebounce() {
        this(DEFAULT_GAP_MS);
    }

    public ScanDebounce(long gapMs) {
        this.gapMs = Math.max(0, gapMs);
    }

    public boolean allow(long nowMs) {
        if (lastMs != Long.MIN_VALUE && nowMs - lastMs < gapMs) {
            return false;
        }
        lastMs = nowMs;
        return true;
    }
}
