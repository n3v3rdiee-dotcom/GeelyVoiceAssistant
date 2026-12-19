package com.geely.voiceassistant;

/**
 * Runs command handling, then cleanup. Cleanup still runs when the command path throws.
 */
public final class SessionFinish {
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
