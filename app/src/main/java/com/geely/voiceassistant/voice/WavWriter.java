package com.geely.voiceassistant.voice;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Writes 16 kHz mono 16-bit PCM. */
public final class WavWriter {
    private WavWriter() {
    }

    public static void write(File file, short[] samples) throws Exception {
        int count = samples == null ? 0 : samples.length;
        ByteBuffer buffer = ByteBuffer.allocate(44 + count * 2).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put(new byte[] {'R', 'I', 'F', 'F'});
        buffer.putInt(36 + count * 2);
        buffer.put(new byte[] {'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
        buffer.putInt(16);
        buffer.putShort((short) 1);
        buffer.putShort((short) 1);
        buffer.putInt(16000);
        buffer.putInt(16000 * 2);
        buffer.putShort((short) 2);
        buffer.putShort((short) 16);
        buffer.put(new byte[] {'d', 'a', 't', 'a'});
        buffer.putInt(count * 2);
        for (int i = 0; i < count; i++) {
            buffer.putShort(samples[i]);
        }
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(buffer.array());
        }
    }
}
