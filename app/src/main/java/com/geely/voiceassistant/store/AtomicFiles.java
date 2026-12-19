package com.geely.voiceassistant.store;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;

/** Writes a file through a neighbour temp file so a failed write leaves the previous file. */
public final class AtomicFiles {
    private AtomicFiles() {
    }

    public static synchronized boolean write(File file, String text) {
        if (file == null) {
            return false;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return false;
        }
        File temp = new File(parent, file.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temp)) {
            output.write((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        } catch (Exception error) {
            temp.delete();
            return false;
        }
        try {
            // Both paths are siblings. A crash must never leave the destination missing.
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (Exception error) {
            temp.delete();
            return false;
        }
    }
}
