package com.geely.voiceassistant;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseCheckTest {
    private JSONObject release(String tag, boolean preview) throws Exception {
        JSONObject apk = new JSONObject().put("name", "GeelyVoiceAssistant-" + tag + ".apk")
                .put("state", "uploaded").put("size", 100).put("browser_download_url", "https://example.org/x");
        return new JSONObject().put("tag_name", tag).put("draft", false).put("prerelease", preview)
                .put("assets", new JSONArray().put(apk)).put("body", "Что нового");
    }

    @Test public void downloadMetadataIsBoundedAndPreserved() throws Exception {
        JSONObject item = release("1.0", false);
        JSONArray items = new JSONArray().put(item);
        JSONObject file = item.getJSONArray("assets").getJSONObject(0);
        String digest = "sha256:" + "a".repeat(64);
        file.put("digest", digest);
        ReleaseCheck selected = ReleaseCheck.latest(items, false);
        assertEquals(100L, selected.size);
        assertEquals(digest, selected.digest);
        file.put("digest", "invalid");
        assertNull(ReleaseCheck.latest(items, false));
        file.put("digest", JSONObject.NULL);
        assertEquals("", ReleaseCheck.latest(items, false).digest);
        file.put("size", Long.MAX_VALUE);
        assertNull(ReleaseCheck.latest(items, false));
    }

    @Test public void comparesNumericallyAndOrdersPreviews() {
        String[] versions = {"0.3-beta", "0.3-beta.2", "0.3-beta.10", "0.3-rc1", "0.3", "0.3.1-beta", "0.10", "1.0"};
        for (int i = 1; i < versions.length; i++) {
            assertTrue(ReleaseCheck.Version.parse(versions[i]).compareTo(ReleaseCheck.Version.parse(versions[i-1])) > 0);
        }
        assertEquals(0, ReleaseCheck.Version.parse("v0.3.0").compareTo(ReleaseCheck.Version.parse("0.3")));
    }

    @Test public void skipsDraftsAndHonorsBothPreviewSignals() throws Exception {
        JSONArray items = new JSONArray().put(release("0.9", true)).put(release("0.8-beta", false))
                .put(release("1.0", false).put("draft", true)).put(release("0.4", false))
                .put(release("0.3", false));
        assertEquals("0.9", ReleaseCheck.latest(items, true).tag);
        assertEquals("0.4", ReleaseCheck.latest(items, false).tag);
    }

    @Test public void onlyBetasDoesNotImplyStableRelease() throws Exception {
        JSONArray items = new JSONArray().put(release("0.2-beta", true)).put(release("0.3-beta", true));
        assertNull(ReleaseCheck.latest(items, false));
        assertEquals("0.3-beta", ReleaseCheck.latest(items, true).tag);
    }

    @Test public void ignoresUnknownTagsAndMissingArtifacts() throws Exception {
        JSONObject missing = release("4.0", false);
        missing.remove("assets");
        JSONObject wrong = release("2.0", false);
        wrong.getJSONArray("assets").getJSONObject(0).put("name", "app-debug.apk");
        JSONObject pending = release("2.1", false);
        pending.getJSONArray("assets").getJSONObject(0).put("state", "new");
        assertNull(ReleaseCheck.latest(new JSONArray().put(wrong).put(pending)
                .put(release("3.0/../download", false)).put(missing)
                .put(release("5.0", false).put("assets", new JSONArray())), true));
    }

    @Test public void acceptsVersionPrefixAndMissingNotes() throws Exception {
        JSONObject entry = release("1.0", false).put("tag_name", "v1.0").put("body", JSONObject.NULL);
        ReleaseCheck item = ReleaseCheck.latest(new JSONArray().put(entry), false);
        assertEquals("", item.notes);
        assertEquals(ReleaseCheck.PAGE + "/download/v1.0/GeelyVoiceAssistant-1.0.apk", item.download);
    }

    @Test public void usesOnlyProjectLinks() throws Exception {
        ReleaseCheck item = ReleaseCheck.latest(new JSONArray().put(release("0.3-beta", true)), true);
        assertEquals("Что нового", item.notes);
        assertEquals(ReleaseCheck.PAGE + "/download/0.3-beta/GeelyVoiceAssistant-0.3-beta.apk", item.download);
    }

    @Test(expected = IOException.class) public void rejectsOversizedResponses() throws Exception {
        ReleaseCheck.read(new ByteArrayInputStream(new byte[2 * 1024 * 1024 + 1]));
    }
}
