package com.geely.voiceassistant.speech;

import com.geely.voiceassistant.voice.WakeTurn;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class SpeechReviewTest {
    private SpeechReview phrase() {
        SpeechReview review = new SpeechReview();
        short[] samples = new short[16000];
        Arrays.fill(samples, 4000, 8000, (short)500);
        review.add(samples, samples.length);
        return review;
    }

    @Test public void startSilenceNeverDropsQuietInput() {
        short[] data = new short[1600];
        data[1599] = -17;
        assertTrue(SpeechReview.silent(data, 1599));
        assertFalse(SpeechReview.silent(data, 1600));
    }

    @Test public void secondPassHasPreRollAndTail() {
        float[] pcm = phrase().window();
        assertTrue(pcm.length > SpeechReview.PRE_ROLL + 4000);
        assertEquals(0, pcm[0], 0);
        assertTrue(pcm[SpeechReview.PRE_ROLL + 320] > 0);
        assertEquals(0, pcm[pcm.length-1], 0);
    }

    @Test public void discardPopsAndNeverReplayAnOverflowTail() {
        SpeechReview review = new SpeechReview();
        short[] pop = new short[1600];
        Arrays.fill(pop, 0, 640, Short.MIN_VALUE);
        review.add(pop, pop.length);
        assertNull(review.window());
        review = phrase();
        review.add(new short[360000], 360000);
        assertNull(review.window());
        review.reset();
        assertNull(review.window());
    }

    @Test public void endpointGraceIsBoundedAndNeverDelaysShortCommands() {
        SpeechReview review = new SpeechReview();
        assertFalse(review.complete("включи"));
        assertTrue(review.complete("плей"));
        assertTrue(review.complete("стоп"));
        review.add(new short[4800],4800);
        assertTrue(review.complete("включи"));
        review.reset();
        assertFalse(review.complete("выключи"));
    }

    @Test public void contradictoryActionsFailClosed() {
        assertEquals("", CommandAgreement.decide("включи кондиционер","выключи кондиционер"));
        assertEquals("", CommandAgreement.decide("выключи кондиционер","включи кондиционер"));
        assertEquals("", CommandAgreement.decide("выключи кондиционер","не выключай кондиционер"));
        assertEquals("", CommandAgreement.decide("включи кондиционер",""));
        assertEquals("", CommandAgreement.decide("включи кондиционер","пожалуйста выключи кондиционер"));
        assertEquals("найди почему не работает радио",phrase().finish("найди почему не работает радио",null,
                pcm -> {throw new AssertionError();}));
        assertEquals("", phrase().finish("привет джилли включи кондиционер","привет джилли",
                pcm -> "привет джилли выключи кондиционер"));
    }

    @Test public void oppositeVerbsInAnAgreedChainRemainSeparate() {
        String chain = "включи кондиционер и выключи подогрев руля";
        assertEquals(chain,CommandAgreement.decide(chain,chain));
        assertEquals("",CommandAgreement.decide(chain,"включи кондиционер и включи подогрев руля"));
    }

    @Test public void noActionsFromNegativesOrIdleConversation() {
        for (String text : new String[]{"не включай кондиционер","не открывай карплей",
                "не поднимай щётки вверх","не включи подогрев жуля","пауза и не открывай карплей"}) {
            assertEquals("", phrase().finish(text,null,pcm -> {throw new AssertionError();}));
        }
        String missed = "это джилли включи кондиционер";
        assertEquals(missed, phrase().finish(missed,"привет джилли",pcm -> {throw new AssertionError();}));
        assertFalse(WakeTurn.of(missed,"привет джилли").matched);
    }

    @Test public void onlyExactContextCanChangeText() {
        assertEquals("выключи подогрев руля",CommandAgreement.correct("выключи подогрев жуля"));
        assertEquals("включи подогрев руля",CommandAgreement.correct("включи подогрев рулем"));
        assertEquals("щетки вверх",CommandAgreement.correct("четки вверх"));
        assertEquals("открой карплей",CommandAgreement.correct("открой открой карплей"));
        assertEquals("позвони жуля",CommandAgreement.correct("позвони жуля"));
        assertEquals("ой",CommandAgreement.decide("ой","плей"));
        assertEquals("на ноги",CommandAgreement.decide("на ноги","обдув на лицо"));
        assertEquals("обдув на ноги",phrase().finish("на ноги",null,pcm -> "обдув на ноги"));
    }

    @Test public void splitWakeStillRequiresGreeting() {
        assertTrue(WakeTurn.of("привет джи ли домой","привет джилли").matched);
        assertFalse(WakeTurn.of("джи ли домой","привет джилли").matched);
        assertFalse(WakeTurn.of("привет жили","привет джилли").matched);
        assertFalse(WakeTurn.of("привет джи ли","ок машина").matched);
    }

    @Test public void oneRetryAtMostAndNoHistoryAcrossReset() {
        SpeechReview review = phrase();
        assertEquals("стоп",review.finish("стопп", null, pcm -> "стоп"));
        assertTrue(review.retried);
        review.reset();
        assertFalse(review.retried);
        assertEquals("на ноги",review.finish("на ноги", null, pcm -> {throw new AssertionError();}));
    }
}
