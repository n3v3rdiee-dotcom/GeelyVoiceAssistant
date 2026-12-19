package com.geely.voiceassistant;

import com.geely.voiceassistant.widget.ScanDebounce;
import org.junit.Assert;
import org.junit.Test;

public class ScanDebounceTest {
    @Test
    public void scansInsideTheGapAreDropped() {
        ScanDebounce debounce = new ScanDebounce(300);
        Assert.assertTrue(debounce.allow(1000));
        Assert.assertFalse(debounce.allow(1100));
        Assert.assertFalse(debounce.allow(1299));
        Assert.assertTrue(debounce.allow(1300));
    }
}
