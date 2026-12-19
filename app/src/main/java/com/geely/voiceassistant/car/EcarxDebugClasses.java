package com.geely.voiceassistant.car;

import android.content.Context;
import android.content.pm.ApplicationInfo;

/** Debug-only fallback. Release builds keep Class.forName and never open the stub. */
final class EcarxDebugClasses {
    private static final String STUB = "com.geely.ecarxemulator";
    private static ClassLoader stubLoader;

    private EcarxDebugClasses() {
    }

    static Class<?> load(Context context, String name) throws ClassNotFoundException {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException missing) {
            ClassLoader loader = debugStubLoader(context);
            if (loader == null) {
                throw missing;
            }
            return Class.forName(name, true, loader);
        }
    }

    private static synchronized ClassLoader debugStubLoader(Context context) {
        if (context == null) {
            return null;
        }
        if ((context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            return null;
        }
        if (stubLoader != null) {
            return stubLoader;
        }
        try {
            Context stub = context.createPackageContext(
                    STUB, Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY);
            stubLoader = stub.getClassLoader();
            return stubLoader;
        } catch (Exception ignored) {
            return null;
        }
    }
}
