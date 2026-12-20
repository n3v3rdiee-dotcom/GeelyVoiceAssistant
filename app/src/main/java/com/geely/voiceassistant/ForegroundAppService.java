package com.geely.voiceassistant;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import com.geely.voiceassistant.widget.ScanDebounce;
import com.geely.voiceassistant.widget.VoiceWidgetVisibility;

public final class ForegroundAppService extends AccessibilityService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean scanPending;
    private final Runnable scan = () -> {
        scanPending = false;
        VoiceWidgetVisibility.refreshUnderVoice();
        VoiceWidgetVisibility.recheckOverlay();
    };

    @Override
    protected void onServiceConnected() {
        VoiceWidgetVisibility.attach(this);
        scan.run();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
            return;
        }
        CharSequence packageName = event.getPackageName();
        CharSequence className = event.getClassName();
        VoiceWidgetVisibility.noteForeground(
                packageName == null ? null : packageName.toString(),
                className == null ? null : className.toString());
        // Frequent launcher updates must not postpone a pending visibility check forever.
        if (!scanPending) {
            scanPending = true;
            main.postDelayed(scan, ScanDebounce.DEFAULT_GAP_MS);
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(scan);
        VoiceWidgetVisibility.detach(this);
        super.onDestroy();
    }
}
