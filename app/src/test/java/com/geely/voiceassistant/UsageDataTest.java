package com.geely.voiceassistant;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class UsageDataTest {
    @Test public void newestFiftyEntriesSurvive() throws Exception {
        JSONArray log = new JSONArray();
        for (int i = 0; i < 57; i++) {
            log = UsageData.prepend(log, UsageData.entry(i, "текст", "ответ", UsageData.Result.OK, 450, 12));
        }
        assertEquals(50, log.length());
        assertEquals(56, log.getJSONObject(0).getLong("time"));
        assertEquals(7, log.getJSONObject(49).getLong("time"));
        assertEquals(12, log.getJSONObject(0).getInt("route"));
        assertEquals("ответ", log.getJSONObject(0).getString("reply"));
    }

    @Test public void favoriteIsCaseInsensitiveAndRemovable() {
        JSONArray list = UsageData.toggle(new JSONArray(), " Температура ");
        assertEquals("Температура", list.optString(0));
        assertEquals(0, UsageData.toggle(list, "температура").length());
        assertEquals(0, UsageData.toggle(list, " ").length());
    }

    @Test public void fullFavoritesNeverSilentlyDropExistingPhrases() {
        JSONArray list = new JSONArray();
        for (int i = 0; i < 55; i++) list = UsageData.toggle(list, "a" + i);
        assertEquals(50, list.length());
        assertEquals("a0", list.optString(49));
        assertEquals(49, UsageData.toggle(list, "a0").length());
    }

    @Test public void malformedDataDoesNotBreakNextSession() {
        assertEquals(0, UsageData.list("[").length());
        assertEquals(0, UsageData.stats("!").length());
        assertTrue(UsageData.summary(new JSONObject()).contains("Сеансов — 0"));
    }

    @Test public void clippingPreservesUnicode() {
        assertEquals("a".repeat(511), UsageData.clip("a".repeat(511) + "🚗"));
        assertEquals("", UsageData.clip(null));
    }

    @Test public void timeoutDoesNotSkewAverages() throws Exception {
        JSONObject data = new JSONObject();
        UsageData.add(data, UsageData.Result.OK, 1000, 50);
        UsageData.add(data, UsageData.Result.FAILED, 2000, 30);
        UsageData.add(data, UsageData.Result.UNKNOWN, 3000, 10);
        UsageData.add(data, UsageData.Result.TIMEOUT, 9000, 0);
        String report = UsageData.summary(data);
        assertTrue(report.contains("До получения текста — 2000 мс"));
        assertTrue(report.contains("Выполнение — 30 мс"));
        assertEquals(10, data.getLong("lastRoute"));
        for (UsageData.Result result : UsageData.Result.values()) assertEquals(1, data.getInt(result.name()));
        assertFalse(data.has("text"));
        assertFalse(data.has("reply"));
    }
}
