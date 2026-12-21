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
        java.util.List<Integer> progress = new java.util.ArrayList<>();
        ApkDownload.copy(new ByteArrayInputStream(new byte[]{97,98,99}), out, 3, SHA, progress::add);
        assertEquals(java.util.Arrays.asList(99, 100), progress);
        assertArrayEquals(new byte[]{97,98,99}, out.toByteArray());
    }

    @Test public void networkAndStorageFailuresNeverFinishAndRetryStartsClean() throws IOException {
        java.util.List<Integer> progress = new java.util.ArrayList<>();
        java.io.InputStream disconnected = new java.io.InputStream() {
            public int read() throws IOException { throw new IOException("disconnected"); }
        };
        java.io.OutputStream full = new java.io.OutputStream() {
            public void write(int value) throws IOException { throw new IOException("disk full"); }
        };
        byte[] bytes = {97,98,99};
        assertThrows(IOException.class, () -> ApkDownload.copy(disconnected, new ByteArrayOutputStream(), 3, SHA, progress::add));
        assertThrows(IOException.class, () -> ApkDownload.copy(new ByteArrayInputStream(bytes), full, 3, SHA, progress::add));
        assertThrows(IOException.class, () -> ApkDownload.copy(new ByteArrayInputStream(bytes), new ByteArrayOutputStream(), 3, "bad", progress::add));
        assertFalse(progress.contains(100));
        ByteArrayOutputStream retry = new ByteArrayOutputStream();
        ApkDownload.copy(new ByteArrayInputStream(bytes), retry, 3, SHA, progress::add);
        assertArrayEquals(bytes, retry.toByteArray());
        assertEquals(Integer.valueOf(100), progress.get(progress.size() - 1));
    }

    @Test public void incompleteOversizedOrCorruptFile() {
        for (byte[] bytes : new byte[][]{{97,98}, {97,98,99,100}, {97,98,100}}) {
            assertThrows(IOException.class, () -> ApkDownload.copy(new ByteArrayInputStream(bytes),
                    new ByteArrayOutputStream(), 3, SHA, percent -> {}));
        }
    }
}
