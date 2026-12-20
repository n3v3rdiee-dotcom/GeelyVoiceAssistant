package com.geely.voiceassistant.widget;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.lang.ref.WeakReference;
import java.util.List;

/** Whether the voice card is actually on screen. A bound id only means the launcher still holds it. */
public final class VoiceWidgetVisibility {
    private static final String WIDGET_STATUS_ID = "com.geely.voiceassistant:id/voiceWidgetStatus";
    private static final String WIDGET_TITLE_ID = "com.geely.voiceassistant:id/voiceWidgetTitle";
    private static final String WIDGET_ROOT_ID = "com.geely.voiceassistant:id/voiceWidgetRoot";
    private static final String WIDGET_TITLE = "Голосовой помощник";
    private static final String LAUNCHER_PACKAGE = "com.geely.atlaslauncher";
    private static final String APP_PACKAGE = "com.geely.voiceassistant";

    private static WeakReference<AccessibilityService> service = new WeakReference<>(null);
    private static String underPackage;
    private static String underClass;
    private static boolean voiceOverlay;
    private static final ScanDebounce refreshDebounce = new ScanDebounce();
    private static WeakReference<Runnable> overlayCheck = new WeakReference<>(null);

    private VoiceWidgetVisibility() {
    }

    public static void attach(AccessibilityService accessibilityService) {
        service = new WeakReference<>(accessibilityService);
    }

    public static void detach(AccessibilityService accessibilityService) {
        if (service.get() == accessibilityService) {
            service.clear();
            underPackage = null;
            underClass = null;
        }
    }

    public static void watchOverlay(Runnable check) {
        overlayCheck = new WeakReference<>(check);
        voiceOverlay = true;
    }

    public static void stopWatching(Runnable check) {
        if (overlayCheck.get() == check) {
            overlayCheck.clear();
            voiceOverlay = false;
        }
    }

    public static void recheckOverlay() {
        Runnable check = overlayCheck.get();
        if (check != null) check.run();
    }

    public static void noteForeground(String packageName, String className) {
        if (packageName == null) {
            return;
        }
        if (className == null || !className.contains("Activity")) {
            return;
        }
        if (className.endsWith("ListeningActivity") || "com.android.systemui".equals(packageName)) {
            return;
        }
        underPackage = packageName;
        underClass = className;
    }

    public static void refreshUnderVoice() {
        AccessibilityService current = service.get();
        if (current == null) {
            return;
        }
        if (!refreshDebounce.allow(SystemClock.elapsedRealtime())) {
            return;
        }
        List<AccessibilityWindowInfo> windows;
        try {
            windows = current.getWindows();
        } catch (Exception ignored) {
            return;
        }
        if (windows == null || windows.isEmpty()) {
            return;
        }
        AccessibilityNodeInfo chosen = null;
        int chosenLayer = Integer.MIN_VALUE;
        boolean skippedOverlay = false;
        int overlayLayer = Integer.MIN_VALUE;
        for (int i = 0; i < windows.size(); i++) {
            AccessibilityWindowInfo window = windows.get(i);
            if (window == null || window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) {
                continue;
            }
            AccessibilityNodeInfo root = null;
            try {
                root = window.getRoot();
                if (root == null || root.getPackageName() == null) {
                    continue;
                }
                String packageName = root.getPackageName().toString();
                if ("com.android.systemui".equals(packageName)) {
                    continue;
                }
                int layer = window.getLayer();
                if (voiceOverlay && APP_PACKAGE.equals(packageName) && layer >= overlayLayer) {
                    overlayLayer = layer;
                }
                if (layer >= chosenLayer) {
                    if (chosen != null) {
                        chosen.recycle();
                    }
                    chosen = root;
                    chosenLayer = layer;
                    root = null;
                }
            } catch (Exception ignored) {
            } finally {
                if (root != null) {
                    root.recycle();
                }
            }
        }
        if (chosen == null) {
            return;
        }
        try {
            String packageName = chosen.getPackageName() == null ? null : chosen.getPackageName().toString();
            if (voiceOverlay && APP_PACKAGE.equals(packageName) && chosenLayer == overlayLayer) {
                skippedOverlay = true;
            }
            if (!skippedOverlay) {
                rememberUnder(packageName, chosen);
                return;
            }
        } finally {
            chosen.recycle();
        }
        int underLayer = Integer.MIN_VALUE;
        for (int i = 0; i < windows.size(); i++) {
            AccessibilityWindowInfo window = windows.get(i);
            if (window == null || window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) {
                continue;
            }
            if (window.getLayer() >= overlayLayer) {
                continue;
            }
            AccessibilityNodeInfo root = null;
            try {
                root = window.getRoot();
                if (root == null || root.getPackageName() == null) {
                    continue;
                }
                String packageName = root.getPackageName().toString();
                if ("com.android.systemui".equals(packageName)) {
                    continue;
                }
                if (window.getLayer() >= underLayer) {
                    underLayer = window.getLayer();
                    rememberUnder(packageName, root);
                }
            } catch (Exception ignored) {
            } finally {
                if (root != null) {
                    root.recycle();
                }
            }
        }
    }

    private static void rememberUnder(String packageName, AccessibilityNodeInfo root) {
        if (packageName == null) {
            return;
        }
        underPackage = packageName;
        if (LAUNCHER_PACKAGE.equals(packageName)) {
            underClass = "com.mmwtl.atlaslauncher.HomeActivity";
            return;
        }
        CharSequence className = root == null ? null : root.getClassName();
        underClass = className == null ? null : className.toString();
    }

    public static Boolean widgetOnScreen() {
        AccessibilityService current = service.get();
        if (current == null) {
            return null;
        }
        // A new session may start just after switching apps. Never reuse a previous window's result.
        List<AccessibilityWindowInfo> windows;
        try {
            windows = current.getWindows();
        } catch (Exception ignored) {
            return null;
        }
        if (windows == null || windows.isEmpty()) return null;
        boolean scanned = false;
        for (int i = 0; i < windows.size(); i++) {
            AccessibilityWindowInfo window = windows.get(i);
            if (window == null || window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = null;
            try {
                root = window.getRoot();
                if (root == null) {
                    continue;
                }
                CharSequence owner = root.getPackageName();
                if (owner == null || "com.android.systemui".contentEquals(owner)
                        || (voiceOverlay && APP_PACKAGE.contentEquals(owner))) continue;
                if (LAUNCHER_PACKAGE.contentEquals(owner) && containsVisibleWidget(root)) return Boolean.TRUE;
                scanned = true;
            } catch (Exception ignored) {
            } finally {
                if (root != null) {
                    root.recycle();
                }
            }
        }
        return scanned ? Boolean.FALSE : null;
    }

    public static boolean launcherUnderVoice() {
        if (service.get() == null) return false;
        if (voiceOverlay) {
            refreshUnderVoice();
        }
        return LAUNCHER_PACKAGE.equals(underPackage)
                && (underClass == null || underClass.contains("HomeActivity"));
    }

    /**
     * Atlas exposes the card in the launcher tree, but the platform text and id
     * searches do not enter that app-widget host. Walk the children instead.
     */
    private static boolean containsVisibleWidget(AccessibilityNodeInfo root) {
        return new WidgetSearch().visible(root, 0);
    }

    // Bound both binder calls and recursion on large or malformed launcher trees.
    private static final class WidgetSearch {
        private int remaining = 320;

        boolean visible(AccessibilityNodeInfo node, int depth) {
            if (matchesWidget(node) && onScreen(node)) return true;
            if (depth >= 24) return false;
            int count = node.getChildCount();
            for (int i = 0; i < count && remaining > 0; i++) {
                remaining--;
                AccessibilityNodeInfo child = null;
                try {
                    child = node.getChild(i);
                    if (child != null && visible(child, depth + 1)) return true;
                } catch (IllegalStateException ignored) {
                    // The launcher may remove a child during the scan.
                } finally {
                    if (child != null) child.recycle();
                }
            }
            return false;
        }
    }

    private static boolean matchesWidget(AccessibilityNodeInfo node) {
        return matchesWidget(node.getViewIdResourceName(), node.getText(), node.getContentDescription());
    }

    static boolean matchesWidget(String id, CharSequence text, CharSequence description) {
        if (WIDGET_ROOT_ID.equals(id) || WIDGET_TITLE_ID.equals(id) || WIDGET_STATUS_ID.equals(id)) {
            return true;
        }
        if (text != null && WIDGET_TITLE.contentEquals(text)) {
            return true;
        }
        return description != null && WIDGET_TITLE.contentEquals(description);
    }

    private static boolean onScreen(AccessibilityNodeInfo node) {
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            return false;
        }
        return node.isVisibleToUser();
    }
}
