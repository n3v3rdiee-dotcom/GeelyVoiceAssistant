package com.geely.voiceassistant.voice;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.geely.voiceassistant.voice.EffectControl.*;

public class EffectControlTest {
    private static final class Fake implements Device {
        boolean enabled, blocked, refused, ignored;
        int writes, releases;
        public boolean controlled() { return !blocked; }
        public boolean enabled() { return enabled; }
        public boolean set(boolean state) {
            writes++;
            if (!refused && !ignored) enabled = state;
            return !refused;
        }
        public void release() { releases++; }
    }

    @Test public void controlReturnsAfterInterruptionWithoutRecreatingDevice() {
        Fake f = new Fake();
        EffectControl control = new EffectControl();
        control.apply(ON, () -> f);
        f.enabled = false;
        f.blocked = true;
        control.restore();
        assertFalse(f.enabled);
        f.blocked = false;
        control.restore();
        control.restore();
        assertTrue(f.enabled);
        assertEquals(2, f.writes);
        assertEquals(0, f.releases);
        control.apply(SYSTEM, () -> f);
        f.enabled = true;
        control.restore();
        assertTrue(f.enabled);
    }

    @Test public void legacyAndInvalidPreferences() {
        assertEquals(SYSTEM, mode(-1, true));
        assertEquals(OFF, mode(-1, false));
        assertEquals(SYSTEM, mode(4, true));
        assertEquals(ON, mode(1, false));
        assertEquals(OFF, mode(2, true));
    }

    @Test public void systemPreservesDefaultAndRestoresItOnSameSession() {
        for (boolean initial : new boolean[]{false, true}) {
            Fake f = new Fake();
            f.enabled = initial;
            EffectControl effect = new EffectControl();
            effect.apply(SYSTEM, () -> f);
            assertEquals(0, f.writes);
            for (int i = 0; i < 20; i++) {
                int requested = initial ? OFF : ON;
                effect.apply(requested, () -> { throw new AssertionError(); });
                effect.apply(requested, () -> f);
                assertNotEquals(initial, f.enabled);
                effect.apply(SYSTEM, () -> f);
                assertEquals(initial, f.enabled);
            }
            assertEquals(40, f.writes);
            effect.close();
            effect.close();
            assertEquals(1, f.releases);
        }
    }

    @Test public void noControlMeansNoWriteAndLiveStatus() {
        Fake f = new Fake();
        f.blocked = true;
        EffectControl effect = new EffectControl();
        effect.apply(ON, () -> f);
        assertEquals(0, f.writes);
        assertEquals("выключено (нет управления)", effect.status());
        f.enabled = true;
        effect.refresh();
        assertEquals("включено (нет управления)", effect.status());
    }

    @Test public void checksBothReturnCodeAndActualState() {
        for (boolean refused : new boolean[]{false, true}) {
            Fake f = new Fake();
            f.refused = refused;
            f.ignored = true;
            EffectControl effect = new EffectControl();
            effect.apply(ON, () -> f);
            assertEquals("выключено (ошибка применения)", effect.status());
        }
    }

    @Test public void unavailableOrBrokenEffectDoesNotBlockOtherEffect() {
        EffectControl ns = new EffectControl(), aec = new EffectControl();
        ns.apply(ON, () -> null);
        assertEquals("недоступно", ns.status());
        ns.apply(OFF, () -> { throw new SecurityException(); });
        assertEquals("ошибка эффекта", ns.status());
        ns.apply(ON, () -> { throw new UnsatisfiedLinkError(); });
        aec.apply(ON, Fake::new);
        assertEquals("включено", aec.status());
        ns.close();
        ns.apply(ON, Fake::new);
        assertEquals("включено", ns.status());
    }

    @Test public void levelsIgnoreStaleSamplesAndAvoidInfiniteRatios() {
        LevelWindow w = new LevelWindow();
        for (int i = 0; i < 100; i++) w.add(0);
        assertTrue(w.summary().contains("ниже"));
        for (int i = 0; i < 100; i++) w.add(i < 80 ? 10 : 100);
        assertTrue(w.summary().contains("20 дБ"));
        w.clear();
        assertEquals("", w.summary());
    }
}
