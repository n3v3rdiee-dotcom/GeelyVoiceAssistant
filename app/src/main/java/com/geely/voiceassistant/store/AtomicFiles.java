package com.geely.voiceassistant.store;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Writes a file through a neighbour temp file so a failed write leaves the previous file. */
public final class AtomicFiles {
    private AtomicFiles() {
    }

    public static boolean write(File file, String text) {
        if (file == null) {
            return false;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return false;
        }
        File temp = new File(parent, file.getName() + ".tmp");
        File backup = new File(parent, file.getName() + ".bak");
        try (FileOutputStream output = new FileOutputStream(temp)) {
            output.write((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        } catch (Exception error) {
            temp.delete();
            return false;
        }
        if (file.exists()) {
            backup.delete();
            if (!file.renameTo(backup)) {
                temp.delete();
                return false;
            }
        }
        if (!temp.renameTo(file)) {
            if (backup.exists()) {
                backup.renameTo(file);
            }
            temp.delete();
            return false;
        }
        backup.delete();
        return true;
    }
}
