package com.geely.voiceassistant;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Selects a published APK using only validated repository paths. */
final class ReleaseCheck {
    private static final String REPO = "n3v3rdiee-dotcom/GeelyVoiceAssistant";
    static final String PAGE = "https://github.com/" + REPO + "/releases";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases?per_page=100";
    private static final Pattern TAG = Pattern.compile(
            "v?([0-9]{1,8})[.]([0-9]{1,8})(?:[.]([0-9]{1,8}))?(?:-(alpha|beta|rc)(?:[.-]?([0-9]{1,8}))?)?");
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    static final class Version implements Comparable<Version> {
        private final int[] parts;

        private Version(Matcher match) {
            int stage = switch (match.group(4) == null ? "" : match.group(4)) {
                case "alpha" -> 0;
                case "beta" -> 1;
                case "rc" -> 2;
                default -> 3;
            };
            parts = new int[]{number(match, 1), number(match, 2), number(match, 3), stage, number(match, 5)};
        }

        private static int number(Matcher match, int position) {
            return match.group(position) == null ? 0 : Integer.parseInt(match.group(position));
        }

        static Version parse(String tag) {
            Matcher m = TAG.matcher(tag);
            return m.matches() ? new Version(m) : null;
        }

        @Override public int compareTo(Version other) {
            for (int i = 0; i < parts.length; i++) {
                int cmp = Integer.compare(parts[i], other.parts[i]);
                if (cmp != 0) return cmp;
            }
            return 0;
        }

        boolean preview() {
            return parts[3] < 3;
        }
    }

    final String tag;
    final String notes;
    final String download;
    final Version version;
    final long size;
    final String digest;

    private ReleaseCheck(String tag, String notes, String download, Version version, long size, String digest) {
        this.tag = tag;
        this.notes = notes;
        this.download = download;
        this.version = version;
        this.size = size;
        this.digest = digest;
    }

    static ReleaseCheck latest(JSONArray releases, boolean previews) {
        ReleaseCheck best = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null || release.optBoolean("draft", true)) continue;
            String tag = release.optString("tag_name", "");
            Version version = Version.parse(tag);
            if (version == null || (!previews && (version.preview() || release.optBoolean("prerelease", true)))) continue;
            if (best != null && version.compareTo(best.version) <= 0) continue;
            JSONArray files = release.optJSONArray("assets");
            if (files == null) continue;
            String name = "GeelyVoiceAssistant-" + tag.replaceFirst("^v", "") + ".apk";
            for (int j = 0; j < files.length(); j++) {
                JSONObject file = files.optJSONObject(j);
                if (file == null || !name.equals(file.optString("name")) || file.optLong("size") <= 0
                        || !"uploaded".equals(file.optString("state"))) continue;
                // Construct links from the fixed repo and a validated tag, never from the notes.
                String download = PAGE + "/download/" + tag + "/" + name;
                String notes = release.opt("body") instanceof String body ? body : "";
                long size = file.optLong("size");
                String digest = file.isNull("digest") ? "" : file.optString("digest");
                if (size > 256L * 1024 * 1024 || (!digest.isEmpty() && !digest.matches("sha256:[0-9a-f]{64}"))) continue;
                best = new ReleaseCheck(tag, notes, download, version, size, digest);
                break;
            }
        }
        return best;
    }

    static final class RateLimited extends IOException {}

    static ReleaseCheck fetch(boolean previews) throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(API).openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("User-Agent", "GeelyVoiceAssistant");
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            int status = connection.getResponseCode();
            if (status == 429 || (status == 403 && "0".equals(connection.getHeaderField("X-RateLimit-Remaining")))) {
                throw new RateLimited();
            }
            if (status != 200) throw new IOException();
            try (InputStream input = connection.getInputStream()) {
                return latest(new JSONArray(read(input)), previews);
            }
        } finally {
            connection.disconnect();
        }
    }

    static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = in.read(buffer)) != -1) {
            if (out.size() + count > MAX_BYTES) throw new IOException();
            out.write(buffer, 0, count);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
