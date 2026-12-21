package com.geely.voiceassistant;

/**
 * Runs command handling, then cleanup. Cleanup still runs when the command path throws.
 */
public final class SessionFinish {
    /** Claim a recognition turn once, independently of command text or time. */
    static final class Turn {
        private boolean open;
        void open() { open = true; }
        boolean claim() {
            if (!open) return false;
            open = false;
            return true;
        }
    }

    public interface Action {
        void run();
    }

    private SessionFinish() {
    }

    public static void run(Action command, Action cleanup) {
        try {
            if (command != null) {
                command.run();
            }
        } finally {
            if (cleanup != null) {
                cleanup.run();
            }
        }
    }
}
