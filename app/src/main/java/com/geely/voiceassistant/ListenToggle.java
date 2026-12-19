package com.geely.voiceassistant;

/** Main-thread presses and worker-thread session transitions share this lock. */
final class ListenToggle {
    private boolean pending;
    private boolean fromWidget;
    private boolean active;
    private boolean cancelled;

    synchronized void press(boolean widget) {
        if (active && !cancelled) {
            cancelled = true;
        } else {
            pending = !pending;
            fromWidget = pending && widget;
        }
    }

    synchronized boolean begin(boolean button) {
        if (active || button != pending) {
            return false;
        }
        pending = false;
        active = true;
        return true;
    }

    synchronized boolean showIsland() {
        return active && !fromWidget && !cancelled;
    }

    synchronized boolean cancelled() {
        return cancelled;
    }

    synchronized void end() {
        if (!pending) {
            fromWidget = false;
        }
        active = false;
        cancelled = false;
    }
}
