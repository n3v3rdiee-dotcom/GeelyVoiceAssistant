package com.geely.voiceassistant;

import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URL;
import org.junit.Test;

public class ApkDownloadTest {
    private static final String SHA = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    @Test public void onlyHttpsGitHubHosts() throws Exception {
        assertTrue(ApkDownload.trusted(new URL("https://github.com/a")));
        assertTrue(ApkDownload.trusted(new URL("https://release-assets.githubusercontent.com/a")));
        assertFalse(ApkDownload.trusted(new URL("http://github.com/a")));
        assertFalse(ApkDownload.trusted(new URL("https://github.com.example.org/a")));
        assertFalse(ApkDownload.trusted(new URL("https://example.org@github.com/a")));
    }

    @Test public void fullVerifiedFile() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ApkDownload.copy(new ByteArrayInputStream(new byte[]{97,98,99}), out, 3, SHA,
                percent -> assertEquals(100, percent));
        assertArrayEquals(new byte[]{97,98,99}, out.toByteArray());
    }

    @Test public void incompleteOversizedOrCorruptFile() {
        for (byte[] bytes : new byte[][]{{97,98}, {97,98,99,100}, {97,98,100}}) {
            assertThrows(IOException.class, () -> ApkDownload.copy(new ByteArrayInputStream(bytes),
                    new ByteArrayOutputStream(), 3, SHA, percent -> {}));
        }
    }
}
