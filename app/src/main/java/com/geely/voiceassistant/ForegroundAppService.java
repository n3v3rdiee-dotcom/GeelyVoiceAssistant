package com.geely.voiceassistant;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import com.geely.voiceassistant.widget.ScanDebounce;
import com.geely.voiceassistant.widget.VoiceWidgetVisibility;

public final class ForegroundAppService extends AccessibilityService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable scan = VoiceWidgetVisibility::refreshUnderVoice;

    @Override
    protected void onServiceConnected() {
        VoiceWidgetVisibility.attach(this);
        VoiceWidgetVisibility.refreshUnderVoice();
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
        main.removeCallbacks(scan);
        main.postDelayed(scan, ScanDebounce.DEFAULT_GAP_MS);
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
