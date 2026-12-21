package com.geely.voiceassistant.voice;

import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.os.Build;
import android.telephony.TelephonyManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Wake listening pauses for a phone call or a named recording app.
 * An unnamed client, CarPlay, and Android Auto leave activation running.
 */
public final class CabinMicPolicy {
    private CabinMicPolicy() {
    }

    public static boolean callActive(Context context) {
        try {
            TelephonyManager telephony = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (telephony == null) {
                return false;
            }
            int state = telephony.getCallState();
            return state == TelephonyManager.CALL_STATE_OFFHOOK || state == TelephonyManager.CALL_STATE_RINGING;
        } catch (RuntimeException error) {
            return false;
        }
    }

    /** One coherent snapshot per poll. Never reuse it across calls or projection changes. */
    public static List<AudioRecordingConfiguration> recordings(Context context) {
        try {
            AudioManager audio = context.getSystemService(AudioManager.class);
            if (audio != null) {
                List<AudioRecordingConfiguration> active = audio.getActiveRecordingConfigurations();
                if (active != null) return active;
            }
        } catch (RuntimeException ignored) { }
        return java.util.Collections.emptyList();
    }

    public static boolean namedForeignRecorder(Context context, List<AudioRecordingConfiguration> configs) {
        try {
            String self = context.getPackageName();
            PackageManager packages = context.getPackageManager();
            for (AudioRecordingConfiguration config : configs) {
                if (shouldPauseWake(self, clientPackages(packages, config))) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    static boolean captureSilenced(List<AudioRecordingConfiguration> configs, int sessionId) {
        if (sessionId <= 0) {
            return false;
        }
        // isClientSilenced was added in Android 10. On Android 9 the capture stays as opened.
        if (Build.VERSION.SDK_INT < 29) {
            return false;
        }
        try {
            for (AudioRecordingConfiguration config : configs) {
                if (config.getClientAudioSessionId() == sessionId) {
                    return config.isClientSilenced();
                }
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    /** Empty or unknown clients do not pause. A named ordinary recorder does. */
    public static boolean shouldPauseWake(String selfPackage, List<String> clientPackages) {
        if (clientPackages == null || clientPackages.isEmpty()) {
            return false;
        }
        boolean sawNamedForeign = false;
        for (String client : clientPackages) {
            if (client == null) {
                continue;
            }
            String name = client.trim();
            if (name.isEmpty()) {
                continue;
            }
            if (selfPackage != null && selfPackage.equals(name)) {
                return false;
            }
            if (keepsWake(name)) {
                return false;
            }
            sawNamedForeign = true;
        }
        return sawNamedForeign;
    }

    public static boolean keepsWake(String packageName) {
        if (packageName == null) {
            return false;
        }
        String value = packageName.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) {
            return false;
        }
        if (value.contains("carplay")) {
            return true;
        }
        if (value.contains("androidauto") || value.contains("android.auto")) {
            return true;
        }
        if (value.equals("com.google.android.projection.gearhead")
                || value.startsWith("com.google.android.projection.gearhead.")) {
            return true;
        }
        return value.contains("headunitrevived")
                || value.contains("openheadunit")
                || value.equals("com.geely.headunitrevived");
    }

    private static List<String> clientPackages(PackageManager packages, AudioRecordingConfiguration config) {
        if (uidDenied && packageNameDenied) return java.util.Collections.emptyList();
        List<String> names = new ArrayList<String>();
        int uid = reflectedUid(config);
        if (uid >= 0 && packages != null) {
            String[] found = packages.getPackagesForUid(uid);
            if (found != null) {
                for (String name : found) {
                    if (name != null && !name.trim().isEmpty()) {
                        names.add(name.trim());
                    }
                }
            }
        }
        if (!names.isEmpty()) {
            return names;
        }
        String reflected = reflectedPackage(config);
        if (reflected != null && !reflected.trim().isEmpty()) {
            names.add(reflected.trim());
        }
        return names;
    }

    private static String reflectedPackage(AudioRecordingConfiguration config) {
        if (packageNameDenied) {
            return null;
        }
        try {
            Object value = AudioRecordingConfiguration.class.getMethod("getClientPackageName").invoke(config);
            return value == null ? null : String.valueOf(value);
        } catch (NoSuchMethodException | IllegalAccessException | SecurityException denied) {
            packageNameDenied = true;
        } catch (java.lang.reflect.InvocationTargetException | RuntimeException transientFailure) {
            return null;
        }
        return null;
    }

    private static int reflectedUid(AudioRecordingConfiguration config) {
        if (uidDenied) {
            return -1;
        }
        try {
            Object value = AudioRecordingConfiguration.class.getMethod("getClientUid").invoke(config);
            if (value instanceof Integer) {
                return (Integer) value;
            }
        } catch (NoSuchMethodException | IllegalAccessException | SecurityException denied) {
            uidDenied = true;
        } catch (java.lang.reflect.InvocationTargetException | RuntimeException transientFailure) {
            return -1;
        }
        return -1;
    }

    private static volatile boolean packageNameDenied;
    private static volatile boolean uidDenied;
}
