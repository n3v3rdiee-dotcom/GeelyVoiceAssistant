package com.geely.voiceassistant;

import org.junit.Test;
import static org.junit.Assert.*;

public class AppAccessTest {
    @Test public void android11UsesSettingsForNotifications() {
        assertFalse(AppAccess.NOTIFICATIONS.requestable(30));
        assertFalse(AppAccess.NOTIFICATIONS.requestable(32));
        assertTrue(AppAccess.NOTIFICATIONS.requestable(33));
    }

    @Test public void specialAccessNeverUsesRuntimePrompts() {
        for (AppAccess item : new AppAccess[]{AppAccess.MEDIA, AppAccess.WIDGET,
                AppAccess.OVERLAY, AppAccess.BATTERY}) {
            assertFalse(item.requestable(30));
            assertFalse(item.requestable(36));
        }
    }

    @Test public void microphoneAndPhonePermissionsCanBeGrantedSeparately() {
        for (AppAccess item : new AppAccess[]{AppAccess.MIC, AppAccess.CONTACTS,
                AppAccess.CALLS, AppAccess.PHONE_STATE}) {
            assertTrue(item.requestable(30));
        }
    }
}
