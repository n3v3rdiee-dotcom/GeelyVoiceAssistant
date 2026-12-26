package com.geely.voiceassistant.speech;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class CommandAgreementTest {
    private static SpeechReview capture(int seconds) {
        SpeechReview review = new SpeechReview();
        short[] room = new short[1600];
        Arrays.fill(room, (short)90);
        for (int i = 0; i < seconds * 10; i++) review.add(room,room.length);
        short[] word = new short[8000];
        Arrays.fill(word,(short)800);
        review.add(word,word.length);
        for (int i = 0; i < 10; i++) review.add(room,room.length);
        return review;
    }

    @Test public void mirrorNumberMayDifferAcrossPassesButDirectionMustAgree() {
        for (boolean fold : new boolean[]{true, false}) {
            String first = fold ? "сложить зеркало" : "разложить зеркало";
            String second = fold ? "сложи зеркала" : "разложи зеркала";
            assertEquals(first, capture(1).finish(first, null, pcm -> second));
            assertEquals(second, capture(1).finish(second, null, pcm -> first));
            assertEquals("", capture(1).finish(first, null, pcm -> ""));
            assertEquals("", capture(1).finish(first, null, pcm ->
                    fold ? "разложи зеркала" : "сложи зеркала"));
        }
        String chain = "домой потом сложи зеркало";
        assertEquals(chain, capture(1).finish(chain, null, pcm -> "домой потом сложи зеркала"));
        assertEquals("", capture(1).finish(chain, null, pcm -> "домой потом разложи зеркала"));
        assertEquals("", capture(1).finish("не сложи зеркало", null, pcm -> "сложи зеркала"));
    }

    @Test public void compareOnlyVerifiedVehicleIntents() {
        assertTrue(CommandAgreement.sameVehicleAction("включи кондиционер", "включи кондер"));
        assertTrue(CommandAgreement.sameVehicleAction("температура 22","температура двадцать два"));
        for (String[] pair : new String[][]{
                {"включи кондиционер","выключи кондер"}, {"открой люк","закрой люк"},
                {"сложи зеркало","разложи зеркала"}, {"подними щетки","опусти щетки"},
                {"громче","тише"}, {"следующий трек","предыдущий трек"},
                {"подогрев водителя","подогрев пассажира"},{"левое окно","правое окно"},
                {"передние сиденья","задние сиденья"}, {"температура 22","температура 23"},
                {"включи подогрев руля","включи подогрев зеркал"}}) {
            assertFalse(CommandAgreement.sameVehicleAction(pair[0],pair[1]));
            assertEquals("", CommandAgreement.decide("включи климат потом "+pair[0],
                    "включи климат потом "+pair[1]));
        }
        assertEquals("",capture(1).finish("включи нет выключи кондиционер",null,pcm -> "включи кондиционер"));
    }

    @Test public void recoverOnlyConfirmedAirflow() {
        assertEquals("обдув на лицо и ноги",capture(1).finish("налицо и ноги",null,pcm -> "лицо и ноги"));
        assertNotEquals("обдув на лицо и ноги",capture(1).finish("налицо и ноги",null,pcm -> "ноги"));
        assertEquals("",capture(1).finish("не налицо и ноги",null,pcm -> "лицо и ноги"));
        assertEquals(1.5f,SpeechReview.verificationGain(256,1),0.001f);
        assertEquals(1f,SpeechReview.verificationGain(256,4),0);
    }

    @Test public void irregularReadsReuseEnergyWithoutLosingTheTailOrPreviousTurn() {
        SpeechReview a = new SpeechReview(), b = new SpeechReview();
        short[] wave = new short[32041];
        Arrays.fill(wave, 3300, 15001, (short)245);
        a.add(wave, wave.length);
        for (int i=0; i<wave.length; i+=513) {
            short[] part = Arrays.copyOfRange(wave,i,Math.min(wave.length,i+513));
            b.add(part,part.length);
            b.shortPause("тише");
        }
        assertTrue(b.shortPause("тише"));
        assertArrayEquals(a.window(),b.window(),0f);
        b.add(new short[]{32000},1);
        assertFalse(b.shortPause("тише"));
        b.reset();
        b.add(new short[32041],32041);
        assertNull(b.window());
    }

    @Test public void noIncompleteTargetMayCloseEarly() {
        for (String word : new String[]{"включи подогрев","отключи вентиляцию","сложи","разложи"}) {
            SpeechReview review = capture(0);
            assertFalse(review.complete(word));
            review.add(new short[4800],4800);
            assertTrue(review.complete(word));
        }
    }

    @Test public void wakeNamesKeepTheGreetingAndLiteralQueries() {
        String wake = "привет джилли";
        for (String name : new String[]{"джили", "джилли", "джинли", "джиллин", "джи ли"}) {
            assertFalse(com.geely.voiceassistant.voice.WakeTurn.of(name+" открой карплей",wake).matched);
            assertTrue(com.geely.voiceassistant.voice.WakeTurn.of("привет "+name,wake).matched);
        }
        for (String radio : new String[]{"привет жители", "привет дети", "привет джон", "привет жюри",
                "совет джилли", "открой карплей", "новый джили", "привет джиллинг"})
            assertFalse(radio,com.geely.voiceassistant.voice.WakeTurn.of(radio,wake).matched);
        String query = "найди как отключить обогрев";
        assertEquals(query,capture(0).finish(query,null,x -> { throw new AssertionError(); }));
    }

    @Test public void delayedVoiceStillGetsCheckedThroughMaximumTimeout() {
        for (int delay : new int[]{0, 3, 4, 5, 6, 8, 12, 19, 20}) {
            SpeechReview review = capture(delay);
            AtomicInteger calls = new AtomicInteger();
            assertEquals("", review.finish("включи кондиционер",null,pcm -> {
                calls.incrementAndGet();
                assertTrue(pcm.length < SpeechReview.RATE * 3);
                return "отключи кондиционер";
            }));
            assertEquals(1,calls.get());
            assertEquals(SpeechEngine.Rejection.CONFLICT, review.rejection);
        }
    }

    @Test public void missingEvidenceCanNeverAuthorizeAction() {
        for (SpeechReview review : new SpeechReview[]{new SpeechReview(),capture(24)}) {
            assertEquals("",review.finish("закрой окно",null,pcm -> {throw new AssertionError();}));
            assertEquals(SpeechEngine.Rejection.UNVERIFIED,review.rejection);
            review.reset();
            assertEquals(SpeechEngine.Rejection.NONE,review.rejection);
        }
        assertEquals("",capture(2).finish("подними щетки", null, pcm -> ""));
    }

    @Test public void compareEveryActionAndObjectBeforeDispatchingAnyStep() {
        String[][] cases = {
            {"включи кондиционер","отключи кондиционер"},
            {"включи кондиционер","включи подогрев руля"},
            {"отключи климат","включи климат"},
            {"открой окно","закрой окно"},
            {"закрой заднее окно","закрой переднее окно"},
            {"подними щетки","опусти щетки"},
            {"опусти стекло","подними стекло"},
            {"пауза и включи кондиционер","пауза и выключи кондиционер"},
            {"домой потом закрой окно","домой"},
            {"включи климат и выключи свет","включи свет и выключи климат"},
            {"открой карплей","открой андроид авто"},
            {"включи климат","климат"},
            {"щетки вверх","верни щетки"}
        };
        for (String[] pair : cases) {
            SpeechReview review = capture(1);
            assertEquals(pair[0],"",review.finish(pair[0],null,pcm -> pair[1]));
            assertTrue(review.retried);
        }
    }

    @Test public void acceptEquivalentCommandsAndSameChainInOrder() {
        String chain = "пауза и отключи кондиционер";
        assertEquals(chain,capture(0).finish(chain,null,pcm -> "пауза затем выключи кондиционер"));
        assertEquals("закрой окно",capture(1).finish("закрой окно",null,pcm -> "закрыть окно"));
        assertEquals("выключи подогрев руля",capture(1).finish("выключи подогрев жуля", null,
                pcm -> "выключи подогрев руле"));
    }

    @Test public void cancellationsStopWholeChainButLiteralSearchRemains() {
        for (String text : new String[]{"пауза потом отмени","подними щётки и стоп",
                "закрой окно или открой дверь","не открывай окно","домой потом передумал"}) {
            SpeechReview review = capture(1);
            assertEquals("",review.finish(text,null,pcm -> {throw new AssertionError();}));
            assertEquals(SpeechEngine.Rejection.CANCELLED,review.rejection);
        }
        assertEquals("стоп",capture(1).finish("стоп",null,pcm -> {throw new AssertionError();}));
        assertEquals("найди как отключить звук",capture(2).finish("найди как отключить звук",null,
                pcm -> {throw new AssertionError();}));
        assertEquals("",capture(1).finish("открой окно",null,pcm -> "открой окно потом отмени"));
    }

    @Test public void wakeAndShortWordsCannotInventAnAction() {
        assertEquals("привет джилли открой карплей",capture(2).finish("привет джилли открой открой карплей",
                "привет джилли",pcm -> "привет джили открой карплей"));
        assertEquals("",capture(1).finish("привет джилли открой карплей","привет джилли",
                pcm -> "привет джилли закрой карплей"));
        assertEquals("ой",capture(1).finish("ой",null,pcm -> {throw new AssertionError();}));
        assertTrue(capture(1).complete("тише"));
        assertFalse(capture(1).complete("привет джилли открой"));
        assertFalse(capture(1).complete("включи климат потом"));
    }
    @Test public void distinguishStationaryBackgroundFromAnAttack() {
        short[] frame = new short[1600];
        Arrays.fill(frame,(short)35);
        assertTrue(SpeechReview.silent(frame, frame.length));
        Arrays.fill(frame,0,320,(short)0);
        assertFalse(SpeechReview.silent(frame,frame.length));
        Arrays.fill(frame,(short)80);
        assertFalse(SpeechReview.silent(frame,frame.length));
    }

    @Test public void shortEndpointRequiresAQuietTailAndCompleteWord() {
        SpeechReview review = new SpeechReview();
        short[] frame = new short[1600];
        Arrays.fill(frame,(short)400);
        for(int i=0;i<3;i++) review.add(frame,frame.length);
        Arrays.fill(frame,(short)10);
        for(int i=0;i<7;i++) review.add(frame,frame.length);
        assertFalse(review.shortPause("тише"));
        review.add(frame,frame.length);
        assertTrue(review.shortPause("тише"));
        assertFalse(review.shortPause("открой"));
        assertTrue(review.shortPause("включи кондиционер"));
        assertFalse(review.shortPause("привет джилли"));
        assertTrue(review.shortPause("включи подогрев руля"));
        assertFalse(review.shortPause("выключи"));
        Arrays.fill(frame,(short)120);
        review.add(frame,frame.length);
        assertFalse(review.shortPause("включи подогрев руля"));
    }

    @Test public void mergedWakePhrasesNeverDispatchTheSecondAction() {
        SpeechReview review = capture(1);
        String merged = "привет джилли какая температура привет джилли включи кондиционер";
        assertEquals("",review.finish(merged,"привет джилли",pcm -> {throw new AssertionError();}));
        assertEquals(SpeechEngine.Rejection.CONFLICT,review.rejection);
    }

    @Test public void incompleteOrUnverifiedPhrasesCannotBecomeVehicleActions() {
        for (String ambiguous : new String[]{"выключу подогрев руля", "отключай кондиционер"}) {
            SpeechReview review = capture(2);
            assertEquals("",review.finish(ambiguous,null,pcm -> {throw new AssertionError();}));
            assertEquals(SpeechEngine.Rejection.UNVERIFIED,review.rejection);
        }
        assertEquals("",capture(0).finish("подними стекло",null,pcm -> "подними"));
        assertEquals("",capture(0).finish("опусти стекло",null,pcm -> "стоп"));
    }
    @Test public void quietVerificationDoesNotChangeTheInputOrBoostNoise() {
        short[] pcm = new short[16000];
        Arrays.fill(pcm,3200,9600,(short)120);
        SpeechReview review = new SpeechReview();
        review.add(pcm,pcm.length);
        assertEquals(240f / 32768,review.window()[SpeechReview.PRE_ROLL],0.000001f);
        assertEquals(120,pcm[3200]);
        review.reset();
        Arrays.fill(pcm,(short)120);
        review.add(pcm,pcm.length);
        assertNull(review.window());
    }
}
