package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.WavPcm;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Assert;
import org.junit.Test;

public class WavPcmTest {
    @Test
    public void readsMono16kPcm() throws Exception {
        byte[] wav = wav(new short[] {0, 1000, -1000});
        WavPcm pcm = WavPcm.read(new ByteArrayInputStream(wav));
        Assert.assertArrayEquals(new short[] {0, 1000, -1000}, pcm.samples);
    }

    @Test
    public void rejectsStereo() throws Exception {
        byte[] wav = wav(new short[] {1, 2});
        wav[22] = 2;
        try {
            WavPcm.read(new ByteArrayInputStream(wav));
            Assert.fail("stereo must be rejected");
        } catch (IllegalArgumentException expected) {
            Assert.assertTrue(expected.getMessage().contains("mono"));
        }
    }

    private static byte[] wav(short[] samples) {
        ByteBuffer buffer = ByteBuffer.allocate(44 + samples.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put(new byte[] {'R', 'I', 'F', 'F'});
        buffer.putInt(36 + samples.length * 2);
        buffer.put(new byte[] {'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
        buffer.putInt(16);
        buffer.putShort((short) 1);
        buffer.putShort((short) 1);
        buffer.putInt(16000);
        buffer.putInt(16000 * 2);
        buffer.putShort((short) 2);
        buffer.putShort((short) 16);
        buffer.put(new byte[] {'d', 'a', 't', 'a'});
        buffer.putInt(samples.length * 2);
        for (short sample : samples) {
            buffer.putShort(sample);
        }
        return buffer.array();
    }
}
