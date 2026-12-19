package com.geely.voiceassistant;

import com.geely.voiceassistant.voice.MicCapture;
import org.junit.Assert;
import org.junit.Test;

public class MicReadReasonTest {
    @Test
    public void everyNegativeReadHasAReason() {
        Assert.assertEquals("Микрофон оборвался", MicCapture.readReason(-6));
        Assert.assertEquals("Микрофон не готов к чтению", MicCapture.readReason(-3));
        Assert.assertEquals("Микрофон получил неверный буфер", MicCapture.readReason(-2));
        Assert.assertEquals("Ошибка чтения микрофона -9", MicCapture.readReason(-9));
    }
}
