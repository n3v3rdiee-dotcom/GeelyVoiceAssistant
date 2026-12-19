package com.geely.voiceassistant.speech;

import org.junit.Assert;
import org.junit.Test;

public class VoskPhraseTest {
    @Test
    public void savesFinalTextAndKeepsItForTheNextCall() {
        FakeSource source = new FakeSource();
        VoskPhrase phrase = new VoskPhrase();

        source.nextAcceptFinal = false;
        source.partial = "{\"partial\":\"привет\"}";
        phrase.accept(source, new byte[] {1, 0}, 2);
        Assert.assertEquals("привет", phrase.partial());
        Assert.assertFalse(phrase.endpoint());

        source.nextAcceptFinal = true;
        source.result = "{\"text\":\"привет джилли\"}";
        phrase.accept(source, new byte[] {2, 0}, 2);
        Assert.assertTrue(phrase.endpoint());
        Assert.assertEquals("привет джилли", phrase.partial());
        Assert.assertEquals(1, source.resultCalls);
        Assert.assertTrue(phrase.endpoint());
        Assert.assertEquals(1, source.resultCalls);

        Assert.assertEquals("привет джилли", phrase.finish(source));
        Assert.assertEquals(1, source.resultCalls);
        Assert.assertEquals(0, source.finalCalls);
        Assert.assertFalse(phrase.endpoint());
        Assert.assertEquals("", phrase.partial());

        source.nextAcceptFinal = false;
        source.partial = "{\"partial\":\"пауза\"}";
        phrase.accept(source, new byte[] {3, 0}, 2);
        Assert.assertEquals("пауза", phrase.partial());
        Assert.assertFalse(phrase.endpoint());

        source.nextAcceptFinal = true;
        source.result = "{\"text\":\"пауза\"}";
        phrase.accept(source, new byte[] {4, 0}, 2);
        Assert.assertTrue(phrase.endpoint());
        Assert.assertEquals("пауза", phrase.finish(source));
        Assert.assertEquals(2, source.resultCalls);
        Assert.assertEquals(2, source.resetCalls);
    }

    @Test
    public void finishWithoutEndpointUsesFinalResultOnce() {
        FakeSource source = new FakeSource();
        VoskPhrase phrase = new VoskPhrase();
        source.nextAcceptFinal = false;
        source.partial = "{\"partial\":\"тише\"}";
        phrase.accept(source, new byte[] {1, 0}, 2);
        source.finalResult = "{\"text\":\"тише\"}";
        Assert.assertEquals("тише", phrase.finish(source));
        Assert.assertEquals(0, source.resultCalls);
        Assert.assertEquals(1, source.finalCalls);
        Assert.assertFalse(phrase.endpoint());
    }

    private static final class FakeSource implements VoskPhrase.Source {
        boolean nextAcceptFinal;
        String result = "";
        String partial = "";
        String finalResult = "";
        int resultCalls;
        int finalCalls;
        int resetCalls;

        @Override
        public boolean acceptWaveForm(byte[] pcm, int length) {
            boolean ended = nextAcceptFinal;
            nextAcceptFinal = false;
            return ended;
        }

        @Override
        public String resultJson() {
            resultCalls++;
            String value = result;
            result = "";
            return value;
        }

        @Override
        public String partialJson() {
            return partial;
        }

        @Override
        public String finalJson() {
            finalCalls++;
            String value = finalResult;
            finalResult = "";
            return value;
        }

        @Override
        public void reset() {
            resetCalls++;
            result = "";
            partial = "";
        }
    }
}
