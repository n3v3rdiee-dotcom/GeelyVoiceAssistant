package com.geely.voiceassistant.voice;

import java.util.Arrays;

/** Approximate quiet/loud frame levels, not a calibrated microphone SNR. */
final class LevelWindow {
    private final int[] frames = new int[100];
    private final int[] scratch = new int[100];
    private int next, count;

    void clear() { next = count = 0; }

    void add(int rms) {
        frames[next] = rms;
        next = (next + 1) % frames.length;
        count = Math.min(count + 1, frames.length);
    }

    String summary() {
        if (count < 10) return "";
        System.arraycopy(frames, 0, scratch, 0, count);
        Arrays.sort(scratch, 0, count);
        int floor = scratch[count / 5];
        int high = scratch[count * 9 / 10];
        if (floor == 0) return "\nФон ниже порога измерения";
        return "\nОценка фона RMS " + floor + " · диапазон P20–P90 "
                + Math.round(20 * Math.log10((double)high / floor)) + " дБ";
    }
}
