package com.geely.voiceassistant.widget;

import static org.junit.Assert.*;
import org.junit.Test;

public class ListeningCloudTest {
    @Test public void visibleCardWinsEvenIfLauncherWasNotForegroundBefore() {
        assertTrue(VoiceWidgetProvider.preferWidget(true, false));
        assertFalse(VoiceWidgetProvider.preferWidget(false, true));
    }

    @Test public void keepCloudWhenNoServiceCanIdentifyTheLauncher() {
        assertTrue(VoiceWidgetProvider.preferWidget(null, true));
        assertFalse(VoiceWidgetProvider.preferWidget(null, false));
    }

    @Test public void compactAndRenamedCardsKeepAnIdentifierWhileListening() {
        assertTrue(VoiceWidgetVisibility.matchesWidget("com.geely.voiceassistant:id/voiceWidgetStatus", "Слушаю", null));
        assertTrue(VoiceWidgetVisibility.matchesWidget("com.geely.voiceassistant:id/voiceWidgetTitle", "Мой голос", null));
        assertTrue(VoiceWidgetVisibility.matchesWidget(null, null, "Голосовой помощник"));
        assertFalse(VoiceWidgetVisibility.matchesWidget(null, "Слушаю", null));
    }
}
