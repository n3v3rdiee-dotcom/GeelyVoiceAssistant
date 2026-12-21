package com.geely.voiceassistant.voice;

/** Render the actual application cues as mono PCM16 for the emulator input. */
public final class CueProbe {
    public static void main(String[] args) throws java.io.IOException {
        byte[] gap = new byte[2 * Earcons.RATE];
        System.out.write(gap);
        for (int tone = 0; tone < 6; tone++) {
            for (short sample : Earcons.render(tone, 100)) {
                System.out.write(sample & 255);
                System.out.write((sample >>> 8) & 255);
            }
            System.out.write(gap);
        }
        System.out.write(gap);
        System.out.flush();
    }
}
