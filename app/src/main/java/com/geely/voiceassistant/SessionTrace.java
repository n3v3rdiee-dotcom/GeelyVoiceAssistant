package com.geely.voiceassistant;

import java.util.ArrayDeque;
import com.geely.voiceassistant.Diagnostics.Event;

/** Only enum names and relative timings, bounded even for a stalled session. */
final class SessionTrace {
    private final ArrayDeque<String> events = new ArrayDeque<>();
    private long start;
    private boolean active, failed;
    private String last = "";

    synchronized void begin(long now) {
        events.clear();
        start = now;
        active = true;
        failed = false;
    }

    synchronized void add(Event event, long now) {
        if (!active) return;
        if (events.size() == 40) events.removeFirst();
        events.addLast("+" + Math.max(0, now - start) + "ms " + event.name());
        switch (event) {
            case COMMAND_ERROR, COMMAND_FAILED, MODULE_DISABLED, CAR_BLOCKED, NO_MATCH, TIMEOUT, SESSION_ERROR, AUDIO_ERROR,
                    AUDIO_TIMEOUT, MIC_ERROR, TTS_FAILED, FOCUS_DENIED, ENGINE_ERROR, WORKER_ERROR,
                    ECARX_UNAVAILABLE, ECARX_WRITE_FAILED -> failed = true;
            default -> { }
        }
        if (event == Event.SESSION_END || event == Event.LOG_OFF || event == Event.LOG_EXPIRED) {
            if (failed) last = String.join("\n", events);
            active = false;
            events.clear();
        }
    }

    synchronized String report() {
        String value = active && failed ? String.join("\n", events) : last;
        return value.isEmpty() ? "" : "\nПоследний проблемный сеанс текущего процесса\n" + value;
    }

    synchronized void clear() {
        active = failed = false;
        events.clear();
        last = "";
    }
}
