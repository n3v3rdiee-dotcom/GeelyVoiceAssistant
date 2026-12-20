package com.geely.voiceassistant;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Instant;

/** Single writer. Entries deliberately have no arbitrary message, transcript or exception text. */
final class DiagnosticJournal {
    private final File current;
    private final File previous;
    private final long limit;

    DiagnosticJournal(File dir, long limit) {
        current = new File(dir, "voice.log");
        previous = new File(dir, "voice.previous.log");
        this.limit = limit;
    }

    void append(long timestamp, Diagnostics.Event event) throws IOException {
        byte[] bytes = (Instant.ofEpochMilli(timestamp) + " " + event.name() + "\n")
                .getBytes(StandardCharsets.UTF_8);
        if (current.length() + bytes.length > limit) {
            Files.move(current.toPath(), previous.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        try (FileOutputStream out = new FileOutputStream(current, true)) {
            out.write(bytes);
        }
    }

    long bytes() {
        return current.length() + previous.length();
    }

    long lastUpdate() {
        return current.isFile() ? current.lastModified() : previous.lastModified();
    }

    boolean hasData() {
        return current.length() > 0 || previous.length() > 0;
    }

    void copyTo(OutputStream out) throws IOException {
        if (previous.isFile()) Files.copy(previous.toPath(), out);
        if (current.isFile()) Files.copy(current.toPath(), out);
    }

    void clear() throws IOException {
        Files.deleteIfExists(previous.toPath());
        Files.deleteIfExists(current.toPath());
    }
}
