package com.geely.voiceassistant.voice;

/** One effect on one AudioRecord session. Called only by the capture worker. */
public final class EffectControl {
    public static final int SYSTEM = 0, ON = 1, OFF = 2;

    public static int mode(int saved, boolean legacyEnabled) {
        // The old "on" only created an effect. Keep the firmware default on upgrade.
        if (saved < SYSTEM || saved > OFF) return legacyEnabled ? SYSTEM : OFF;
        return saved;
    }

    interface Device {
        boolean controlled();
        boolean enabled();
        boolean set(boolean enabled);
        void release();
    }

    interface Factory { Device create(); }

    private Device device;
    private boolean initial, overridden, failed;
    private int applied = -1;
    private String status = "нет записи";

    String status() { return status; }

    void apply(int mode, Factory factory) {
        if (applied == mode) return;
        applied = mode;
        try {
            if (device == null) {
                device = factory.create();
                if (device == null) {
                    status = "недоступно";
                    return;
                }
                initial = device.enabled();
            }
            boolean controlled = device.controlled();
            boolean wanted = mode == SYSTEM ? initial : mode == ON;
            boolean change = mode != SYSTEM || overridden;
            boolean ok = true;
            if (change && controlled) {
                overridden = true;
                ok = device.set(wanted);
                if (ok && mode == SYSTEM) overridden = false;
            }
            failed = !ok || (controlled && change && device.enabled() != wanted);
            refresh();
        } catch (RuntimeException | LinkageError error) {
            release();
            status = "ошибка эффекта";
        }
    }

    // Reapply only explicit settings lost by the HAL. Never recreate on a live session.
    void restore() {
        if (device == null || applied == SYSTEM || applied < 0) return;
        try {
            if (!device.controlled()) return;
            boolean desired = applied == ON;
            if (device.enabled() != desired) {
                overridden = true;
                failed = !device.set(desired) || device.enabled() != desired;
            } else failed = false;
        } catch (RuntimeException | LinkageError error) {
            failed = true;
        }
    }

    void refresh() {
        if (device == null) return;
        try {
            boolean actual = device.enabled();
            String state = actual ? "включено" : "выключено";
            if (!device.controlled()) status = state + " (нет управления)";
            else if (failed || (applied != SYSTEM && (applied == ON) != actual))
                status = state + " (ошибка применения)";
            else status = state;
        } catch (RuntimeException | LinkageError error) {
            status = "ошибка эффекта";
        }
    }

    private void release() {
        if (device != null) {
            try { device.release(); } catch (RuntimeException | LinkageError ignored) { }
            device = null;
        }
        overridden = false;
    }

    void close() {
        release();
        applied = -1;
        status = "нет записи";
    }
}
