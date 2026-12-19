package com.geely.voiceassistant.command;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

final class AppLaunch {
    private AppLaunch() {
    }

    static boolean open(Context context, String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return false;
        }
        try {
            PackageManager packages = context.getPackageManager();
            Intent launch = packages.getLaunchIntentForPackage(packageName);
            if (launch == null) {
                return false;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launch);
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    static boolean openCategory(Context context, String preferred, Intent fallback) {
        if (open(context, preferred)) {
            return true;
        }
        try {
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(fallback);
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }
}
