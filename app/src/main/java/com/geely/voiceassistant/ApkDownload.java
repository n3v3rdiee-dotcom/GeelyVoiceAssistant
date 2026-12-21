package com.geely.voiceassistant;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;

final class ApkDownload {
    static final String MIME = "application/vnd.android.package-archive";
    private static final AtomicBoolean busy = new AtomicBoolean();

    static Uri save(Context context, ReleaseCheck release, IntConsumer progress) throws IOException {
        if (!busy.compareAndSet(false, true)) throw new IOException("Busy");
        try {
            String name = release.download.substring(release.download.lastIndexOf('/') + 1);
            if (Build.VERSION.SDK_INT < 29) {
                File dir = new File(context.getCacheDir(), "updates");
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
                File apk = new File(dir, name);
                try (OutputStream out = new FileOutputStream(apk)) {
                    fetch(release, out, progress);
                } catch (IOException | RuntimeException failure) {
                    apk.delete();
                    throw failure;
                }
                return FileProvider.getUriForFile(context, context.getPackageName() + ".diagnostics", apk);
            }
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, name);
            values.put(MediaStore.Downloads.MIME_TYPE, MIME);
            values.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException();
            try {
                try (OutputStream out = resolver.openOutputStream(uri)) {
                    if (out == null) throw new IOException();
                    fetch(release, out, progress);
                }
                values.clear();
                values.put(MediaStore.Downloads.IS_PENDING, 0);
                if (resolver.update(uri, values, null, null) != 1) throw new IOException();
                return uri;
            } catch (IOException | RuntimeException failure) {
                try { resolver.delete(uri, null, null); }
                catch (RuntimeException cleanup) { failure.addSuppressed(cleanup); }
                throw failure;
            }
        } finally {
            busy.set(false);
        }
    }

    static boolean trusted(URL url) {
        String host = url.getHost();
        return "https".equals(url.getProtocol()) && url.getUserInfo() == null
                && (url.getPort() == -1 || url.getPort() == 443)
                && ("github.com".equals(host) || host.endsWith(".githubusercontent.com"));
    }

    private static void fetch(ReleaseCheck release, OutputStream out, IntConsumer progress) throws IOException {
        URL url = new URL(release.download);
        for (int i = 0; i < 5 && trusted(url); i++) {
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("User-Agent", "GeelyVoiceAssistant");
                int status = connection.getResponseCode();
                if (status == 200) {
                    try (InputStream in = connection.getInputStream()) {
                        copy(in, out, release.size, release.digest, progress);
                    }
                    return;
                }
                String location = connection.getHeaderField("Location");
                if (status < 300 || status >= 400 || location == null) throw new IOException();
                url = new URL(url, location);
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException();
    }

    static void copy(InputStream in, OutputStream out, long size, String digest, IntConsumer progress)
            throws IOException {
        if (size <= 0) throw new IOException("Invalid APK size");
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IOException(error);
        }
        byte[] buffer = new byte[65536];
        long count = 0;
        int previous = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            count += n;
            if (count > size) throw new IOException();
            sha.update(buffer, 0, n);
            out.write(buffer, 0, n);
            int percent = Math.min(99, (int) (100 * count / size));
            if (percent > previous) progress.accept(percent);
            previous = percent;
        }
        if (count != size) throw new IOException();
        if (!digest.isEmpty()) {
            StringBuilder actual = new StringBuilder("sha256:");
            for (byte b : sha.digest()) actual.append(Integer.toHexString(256 + (b & 255)).substring(1));
            if (!digest.contentEquals(actual)) throw new IOException();
        }
        progress.accept(100);
    }
}
