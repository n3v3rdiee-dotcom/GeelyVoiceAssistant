package com.geely.voiceassistant;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import com.geely.voiceassistant.widget.VoiceWidgetVisibility;

public final class ForegroundAppService extends AccessibilityService {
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
        VoiceWidgetVisibility.refreshUnderVoice();
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        VoiceWidgetVisibility.detach(this);
        super.onDestroy();
    }
}
