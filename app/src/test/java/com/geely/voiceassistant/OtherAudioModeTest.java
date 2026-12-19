package com.geely.voiceassistant;

import com.geely.voiceassistant.store.SettingsStore;
import org.junit.Assert;
import org.junit.Test;

public class OtherAudioModeTest {
    @Test
    public void defaultModeDucksOtherAudio() {
        Assert.assertEquals("duck", SettingsStore.OTHER_AUDIO_DUCK);
        Assert.assertEquals("pause", SettingsStore.OTHER_AUDIO_PAUSE);
        Assert.assertEquals("off", SettingsStore.OTHER_AUDIO_OFF);
    }
}
