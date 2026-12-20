package com.geely.voiceassistant.voice;

/** Preserve the 100 ms speech frames without waiting indefinitely for a full buffer. */
final class CaptureRead {
    interface Source { int read(short[] buffer, int offset, int length); }
    interface Clock {
        long now();
        void pause(long millis) throws InterruptedException;
    }

    // The worker waits for spoken replies. Only consume PCM already queued at that
    // point, without waiting for a new frame or polling a continuous input forever.
    static int discardQueued(Source source, short[] scratch, int capacity) {
        int total = 0;
        for (int i = 0; i < 16 && total < capacity; i++) {
            int length = Math.min(capacity - total, scratch.length);
            int n = source.read(scratch, 0, length);
            if (n < 0) return n;
            total += n;
            if (n < length) break;
        }
        return total;
    }

    static int frame(short[] buffer, Source source, Clock clock) throws InterruptedException {
        long deadline = clock.now() + 100;
        int count = 0;
        while (true) {
            int n = source.read(buffer, count, buffer.length - count);
            if (n < 0) return n;
            count += n;
            if (count == buffer.length) return count;
            long left = deadline - clock.now();
            if (left <= 0) return count;
            // At 16 kHz the missing samples take roughly this long to arrive.
            clock.pause(Math.min(left, Math.max(5L, (buffer.length - count) / 16L)));
        }
    }
}
