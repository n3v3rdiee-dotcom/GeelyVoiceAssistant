package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.CabinMicPolicy;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Assert;
import org.junit.Test;

public class CabinMicPolicyTest {
    private static final String SELF = "com.geely.voiceassistant";

    @Test
    public void unnamedClientKeepsWake() {
        Assert.assertFalse(CabinMicPolicy.shouldPauseWake(SELF, Collections.<String>emptyList()));
        Assert.assertFalse(CabinMicPolicy.shouldPauseWake(SELF, Collections.singletonList("")));
        Assert.assertFalse(CabinMicPolicy.shouldPauseWake(SELF, null));
    }

    @Test
    public void ownCaptureKeepsWake() {
        Assert.assertFalse(CabinMicPolicy.shouldPauseWake(SELF, Collections.singletonList(SELF)));
    }

    @Test
    public void carPlayAndAndroidAutoKeepWake() {
        Assert.assertFalse(CabinMicPolicy.shouldPauseWake(SELF, Collections.singletonList("com.autolink.carplay")));
        Assert.assertFalse(CabinMicPolicy.shouldPauseWake(SELF, Collections.singletonList("com.autolink.carplay.app")));
        Assert.assertFalse(CabinMicPolicy.shouldPauseWake(
                SELF, Collections.singletonList("com.google.android.projection.gearhead")));
        Assert.assertFalse(CabinMicPolicy.shouldPauseWake(SELF, Collections.singletonList("com.geely.headunitrevived")));
        Assert.assertTrue(CabinMicPolicy.keepsWake("com.google.android.projection.gearhead"));
    }

    @Test
    public void namedRecorderPausesWake() {
        Assert.assertTrue(CabinMicPolicy.shouldPauseWake(SELF, Collections.singletonList("com.example.recorder")));
        Assert.assertTrue(CabinMicPolicy.shouldPauseWake(
                SELF, Arrays.asList("com.example.recorder", "com.example.recorder.ui")));
    }
}
