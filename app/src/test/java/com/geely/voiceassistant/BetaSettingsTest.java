package com.geely.voiceassistant;

import static org.junit.Assert.*;
import com.geely.voiceassistant.store.BackupCodec;
import org.json.JSONObject;
import org.junit.Test;

public class BetaSettingsTest {
    @Test public void visualModesAreExclusiveAndKeepExplicitOptOut() {
        assertEquals(ReplyDisplay.AUTO, ReplyDisplay.mode(0));
        assertEquals(ReplyDisplay.AUTO, ReplyDisplay.mode(2));
        assertEquals(ReplyDisplay.OFF, ReplyDisplay.mode(3));
        for (int mode = 0; mode < 4; mode++) {
            assertEquals(mode == 1, ReplyDisplay.notification(ReplyDisplay.mode(mode), false));
            assertFalse(ReplyDisplay.notification(ReplyDisplay.mode(mode), true));
        }
    }

    @Test public void silentRetryDoesNotReplaceRecognitionError() {
        for (UsageData.Result result : UsageData.Result.values()) {
            assertFalse(ReplyDisplay.silentRetry(result, false));
            assertEquals(result == UsageData.Result.TIMEOUT || result == UsageData.Result.UNKNOWN,
                    ReplyDisplay.silentRetry(result, true));
        }
    }

    @Test public void speechSummaryReflectsSavedModeIncludingLegacyPopup() {
        assertEquals("Ответ в облаке или виджете", ReplyDisplay.summary(0, false));
        assertEquals("Ответ показывается уведомлением", ReplyDisplay.summary(1, false));
        assertEquals("Ответ в облаке или виджете", ReplyDisplay.summary(2, false));
        assertEquals("Сообщения выключены", ReplyDisplay.summary(3, false));
        assertEquals("Ответ произносится", ReplyDisplay.summary(1, true));
    }

    @Test public void onlyConfirmedVisibleWidgetReplacesCloud() {
        assertTrue(ReplyDisplay.widget(true, true));
        assertFalse(ReplyDisplay.widget(false, true));
        assertFalse(ReplyDisplay.widget(true, null));
        assertFalse(ReplyDisplay.widget(true, false));
    }

    @Test public void recognitionAndExecutionFailuresHaveDifferentIcons() {
        int unknown = ReplyDisplay.icon(UsageData.Result.UNKNOWN);
        assertEquals(unknown, ReplyDisplay.icon(UsageData.Result.TIMEOUT));
        assertNotEquals(unknown, ReplyDisplay.icon(UsageData.Result.FAILED));
        assertNotEquals(unknown, ReplyDisplay.icon(UsageData.Result.OK));
        assertNotEquals(ReplyDisplay.icon(UsageData.Result.FAILED), ReplyDisplay.icon(UsageData.Result.OK));
    }

    @Test public void oldBackupAndNewAudioRanges() throws Exception {
        JSONObject settings = new JSONObject().put("cue_volume", 26).put("other_audio_mode", "duck");
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("version", 1).put("settings", settings);
        assertTrue(BackupCodec.valid(root));
        for (String key : new String[]{"duck_percent", "cue_tone", "speech_volume", "reply_mode"}) {
            assertTrue(BackupCodec.allowedKey(key));
            settings.put(key, -1);
            assertFalse(BackupCodec.valid(root));
            settings.put(key, 101);
            assertFalse(BackupCodec.valid(root));
            settings.put(key, key.equals("duck_percent") ? 67 : 1);
            assertTrue(BackupCodec.valid(root));
        }
        for (String key : new String[]{"unknown", "rememberUnknown", "stats", "previous"})
            assertFalse(BackupCodec.allowedKey(key));
    }

    @Test public void unknownJournalRequiresConsentAndActualSpeech() {
        for (UsageData.Result result : UsageData.Result.values()) {
            assertFalse(UsageData.logUnknown(false, result, "фраза"));
            assertFalse(UsageData.logUnknown(true, result, "  "));
            assertEquals(result == UsageData.Result.UNKNOWN, UsageData.logUnknown(true, result, "фраза"));
        }
    }

    @Test public void recoveryAttemptsAndSignalReturnsAreDistinct() throws Exception {
        JSONObject stats = new JSONObject();
        UsageData.recovery(stats, false, 1);
        UsageData.recovery(stats, true, 2);
        UsageData.recovery(stats, false, 3);
        assertEquals(2, stats.getInt("reopens"));
        assertEquals(1, stats.getInt("returns"));
        assertEquals(2L, stats.getLong("lastReturn"));
    }
}
