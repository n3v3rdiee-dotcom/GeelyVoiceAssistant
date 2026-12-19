package com.geely.voiceassistant;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/** Floating command notice. A text toast stays visible over the car launcher. */
final class CommandPopup {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Toast current;

    private CommandPopup() {
    }

    static void showStarting(Context context, String command) {
        String text = command == null ? "" : command.trim();
        if (text.isEmpty()) {
            return;
        }
        Context app = context.getApplicationContext();
        String message = app.getString(R.string.notification_command_starting) + ": " + text;
        MAIN.post(() -> {
            if (current != null) {
                current.cancel();
            }
            current = Toast.makeText(app, message, Toast.LENGTH_LONG);
            current.show();
        });
    }
}
