package com.geely.voiceassistant.voice;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Reads a 16 kHz mono 16-bit PCM WAV. Other formats are rejected. */
public final class WavPcm {
    public final short[] samples;

    private WavPcm(short[] samples) {
        this.samples = samples;
    }

    public static WavPcm read(InputStream input) throws Exception {
        byte[] data = readAll(input);
        if (data.length < 44 || !ascii(data, 0, "RIFF") || !ascii(data, 8, "WAVE")) {
            throw new IllegalArgumentException("нужен WAV");
        }
        int offset = 12;
        int channels = 0;
        int rate = 0;
        int bits = 0;
        int dataAt = -1;
        int dataSize = 0;
        while (offset + 8 <= data.length) {
            String id = new String(data, offset, 4, StandardCharsets.US_ASCII);
            int size = le32(data, offset + 4);
            int body = offset + 8;
            if ("fmt ".equals(id)) {
                if (body + 16 > data.length) {
                    throw new IllegalArgumentException("обрезанный WAV");
                }
                int format = le16(data, body);
                channels = le16(data, body + 2);
                rate = le32(data, body + 4);
                bits = le16(data, body + 14);
                if (format != 1) {
                    throw new IllegalArgumentException("нужен PCM");
                }
            } else if ("data".equals(id)) {
                dataAt = body;
                dataSize = size;
                break;
            }
            offset = body + size + (size & 1);
        }
        if (channels != 1 || rate != 16000 || bits != 16 || dataAt < 0) {
            throw new IllegalArgumentException("нужен mono PCM 16 кГц 16 бит");
        }
        int count = Math.min(dataSize, data.length - dataAt) / 2;
        short[] samples = new short[count];
        for (int i = 0; i < count; i++) {
            int lo = data[dataAt + i * 2] & 0xff;
            int hi = data[dataAt + i * 2 + 1];
            samples[i] = (short) ((hi << 8) | lo);
        }
        return new WavPcm(samples);
    }

    private static byte[] readAll(InputStream input) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static boolean ascii(byte[] data, int offset, String value) {
        for (int i = 0; i < value.length(); i++) {
            if (data[offset + i] != (byte) value.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static int le16(byte[] data, int offset) {
        return (data[offset] & 0xff) | ((data[offset + 1] & 0xff) << 8);
    }

    private static int le32(byte[] data, int offset) {
        return le16(data, offset) | (le16(data, offset + 2) << 16);
    }
}
