package com.geely.voiceassistant.voice;

import static android.media.session.PlaybackState.*;
import static org.junit.Assert.*;
import android.media.AudioManager;
import org.junit.Test;

public class AudioPolicyTest {
    @Test public void digitalSilenceReusesEmptyStatsWithoutLosingQuietSpeech() {
        short[] samples = new short[1600];
        assertSame(PcmStats.EMPTY, PcmStats.of(samples, samples.length));
        samples[1599] = -1;
        assertEquals(1, PcmStats.of(samples, samples.length).peak);
        assertFalse(PcmStats.of(samples, samples.length).zero);
    }

    @Test public void sourceSwitchGuardsRestoreButAbsenceIsNotASwitch() {
        assertTrue(AudioPolicy.sourceChanged(3, 7));
        assertTrue(AudioPolicy.sourceChanged(7, 2));
        assertFalse(AudioPolicy.sourceChanged(7, 7));
        assertFalse(AudioPolicy.sourceChanged(-1, 3));
        assertFalse(AudioPolicy.sourceChanged(3, -1));
    }

    @Test public void defaultUsesDuckRegardlessOfChannel() {
        for (int channel : new int[]{1,3}) {
            assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, AudioPolicy.duck(false, channel).gain());
            assertFalse(AudioPolicy.duck(false, channel).systemOnly());
        }
    }

    @Test public void experimentalUsesTransientFocusWithoutVolumeWrites() {
        assertEquals(AudioPolicy.Focus.VOICE, AudioPolicy.duck(true, 1));
        assertEquals(AudioPolicy.Focus.MUSIC, AudioPolicy.duck(true, 3));
        for (int channel : new int[]{1,3}) {
            assertTrue(AudioPolicy.duck(true, channel).systemOnly());
            assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, AudioPolicy.duck(true, channel).gain());
        }
    }

    @Test public void onlyResumeAnExistingPausedSessionWhenNoOtherPlayerStarted() {
        assertTrue(AudioPolicy.mayResume(STATE_PAUSED, false, true));
        assertFalse(AudioPolicy.mayResume(STATE_STOPPED, false, true));
        assertFalse(AudioPolicy.mayResume(STATE_PAUSED, true, true));
        assertFalse(AudioPolicy.mayResume(STATE_PAUSED, false, false));
        assertFalse(AudioPolicy.mayResume(STATE_PLAYING, false, true));
    }

    @Test public void activeSessionWinsAndPauseIgnoresInactiveSessions() {
        assertTrue(AudioPolicy.priority(STATE_PLAYING, 0, true) > AudioPolicy.priority(STATE_PAUSED, ACTION_PLAY, true));
        assertEquals(0, AudioPolicy.priority(STATE_PAUSED, ACTION_PLAY_PAUSE, false));
        assertEquals(0, AudioPolicy.priority(STATE_PLAYING, ACTION_SKIP_TO_NEXT, false));
        assertTrue(AudioPolicy.priority(STATE_PLAYING, ACTION_PAUSE, false) > 0);
        assertTrue(AudioPolicy.priority(STATE_PAUSED, ACTION_PLAY_PAUSE, true) > 0);
    }
}
