package com.geely.voiceassistant;

import android.Manifest;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;
import android.accessibilityservice.AccessibilityServiceInfo;

/** Only user-controllable permissions. Normal manifest permissions have no grant UI. */
enum AppAccess {
    MIC("Микрофон", "Нужен для активации и голосовых команд.", Manifest.permission.RECORD_AUDIO),
    NOTIFICATIONS("Показ уведомлений", "Ответы помощника и состояние службы.", null),
    CONTACTS("Контакты", "Поиск абонента по имени при голосовом звонке.", Manifest.permission.READ_CONTACTS),
    CALLS("Телефонные вызовы", "Набор номера по голосовой команде.", Manifest.permission.CALL_PHONE),
    PHONE_STATE("Состояние телефона", "Приостановка активации на время звонка.", Manifest.permission.READ_PHONE_STATE),
    MEDIA("Доступ к уведомлениям", "Управление плеером и пауза музыки. Android разрешит читать уведомления приложений.", null),
    WIDGET("Специальные возможности", "Служба помощника видит содержимое окон, чтобы определить видимость виджета Atlas.", null),
    OVERLAY("Поверх других приложений", "Дополнительный доступ для фонового запуска интерфейса на некоторых прошивках.", null),
    BATTERY("Работа без ограничений батареи", "Может помочь, если система останавливает помощника в фоне.", null);

    final String title;
    final String purpose;
    private final String permission;

    AppAccess(String title, String purpose, String permission) {
        this.title = title;
        this.purpose = purpose;
        this.permission = permission;
    }

    boolean requestable(int sdk) {
        return this == NOTIFICATIONS ? sdk >= 33 : permission != null;
    }

    String runtimePermission() {
        if (this == NOTIFICATIONS && Build.VERSION.SDK_INT >= 33) {
            return Manifest.permission.POST_NOTIFICATIONS;
        }
        return permission;
    }

    boolean canPrompt(Context context) {
        return requestable(Build.VERSION.SDK_INT)
                && context.checkSelfPermission(runtimePermission()) != PackageManager.PERMISSION_GRANTED;
    }

    enum Status { GRANTED, INACTIVE, MISSING, UNKNOWN }

    Status status(Context context) {
        try {
            if (this == WIDGET) return widgetAccess(context);
            boolean granted = switch (this) {
                case NOTIFICATIONS -> !canPrompt(context)
                        && context.getSystemService(NotificationManager.class).areNotificationsEnabled();
                case MEDIA -> NotificationAccess.enabled(context);
                case OVERLAY -> Settings.canDrawOverlays(context);
                case BATTERY -> context.getSystemService(PowerManager.class)
                        .isIgnoringBatteryOptimizations(context.getPackageName());
                default -> !canPrompt(context);
            };
            return granted ? Status.GRANTED : Status.MISSING;
        } catch (RuntimeException unavailable) {
            return Status.UNKNOWN;
        }
    }

    private static Status widgetAccess(Context context) {
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        ComponentName target = new ComponentName(context, ForegroundAppService.class);
        for (AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (target.equals(ComponentName.unflattenFromString(info.getId()))) return Status.GRANTED;
        }
        // A force-stopped service can be selected in Settings while Android has not rebound it.
        String selected = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (selected != null) {
            for (String entry : selected.split(":")) {
                if (target.equals(ComponentName.unflattenFromString(entry))) return Status.INACTIVE;
            }
        }
        return Status.MISSING;
    }

    static Intent details(Context context) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.getPackageName(), null));
    }

    Intent settings(Context context) {
        return switch (this) {
            case NOTIFICATIONS -> new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
            case MEDIA -> new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            case WIDGET -> new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            case OVERLAY -> new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, details(context).getData());
            case BATTERY -> new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            default -> details(context);
        };
    }
}
