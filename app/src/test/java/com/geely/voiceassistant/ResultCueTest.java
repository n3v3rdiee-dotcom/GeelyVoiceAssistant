package com.geely.voiceassistant;

import com.geely.voiceassistant.store.SettingsStore.Cue;
import org.junit.Test;
import static org.junit.Assert.*;

public class ResultCueTest {
    @Test public void distinguishOutcomeFromSilence() {
        assertEquals(Cue.SUCCESS, AssistantService.resultCue(UsageData.Result.OK));
        assertEquals(Cue.FAILURE, AssistantService.resultCue(UsageData.Result.FAILED));
        assertEquals(Cue.FAILURE, AssistantService.resultCue(UsageData.Result.UNKNOWN));
        assertNull(AssistantService.resultCue(UsageData.Result.TIMEOUT));
    }
}
