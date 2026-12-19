package com.geely.voiceassistant.speech;

import android.content.res.AssetManager;
import com.geely.voiceassistant.voice.PhraseSplit;
import com.geely.voiceassistant.voice.WavPcm;
import java.io.InputStream;

/** Feeds prepared WAV audio straight into SherpaEngine. AudioRecord is not used. */
public final class WavProof {
    public static final class PhraseResult {
        public final boolean modelLoaded;
        public final boolean decoded;
        public final boolean endpoint;
        public final String text;

        PhraseResult(boolean modelLoaded, boolean decoded, boolean endpoint, String text) {
            this.modelLoaded = modelLoaded;
            this.decoded = decoded;
            this.endpoint = endpoint;
            this.text = text == null ? "" : text;
        }
    }

    private WavProof() {
    }

    public static PhraseResult[] recognizeSequence(AssetManager assets, String... files) throws Exception {
        SpeechEngine engine = EngineFactory.create(assets);
        boolean loaded = engine.start();
        if (!loaded) {
            PhraseResult failed = new PhraseResult(false, false, false, engine.status());
            PhraseResult[] failedAll = new PhraseResult[files.length];
            for (int i = 0; i < files.length; i++) {
                failedAll[i] = failed;
            }
            return failedAll;
        }
        try {
            PhraseResult[] results = new PhraseResult[files.length];
            for (int i = 0; i < files.length; i++) {
                if (i > 0) {
                    engine.resetUtterance();
                }
                try (InputStream input = assets.open(files[i])) {
                    results[i] = feed(engine, WavPcm.read(input).samples, true);
                }
            }
            return results;
        } finally {
            engine.stop();
        }
    }

    public static PhraseResult recognizeSamples(AssetManager assets, short[] samples) {
        SpeechEngine engine = EngineFactory.create(assets);
        boolean loaded = engine.start();
        if (!loaded) {
            return new PhraseResult(false, false, false, engine.status());
        }
        try {
            return feed(engine, samples == null ? new short[0] : samples, true);
        } finally {
            engine.stop();
        }
    }

    static PhraseResult feed(SpeechEngine engine, short[] samples, boolean loaded) {
        int offset = 0;
        boolean decoded = false;
        boolean endpoint = false;
        String partial = "";
        short[] chunk = new short[1600];
        while (offset < samples.length) {
            int count = Math.min(chunk.length, samples.length - offset);
            short[] piece = count == chunk.length ? chunk : new short[count];
            System.arraycopy(samples, offset, piece, 0, count);
            engine.accept(piece, count);
            decoded = true;
            partial = engine.partial();
            if (engine.endpoint()) {
                endpoint = true;
            }
            offset += count;
        }
        short[] silence = new short[1600];
        for (int i = 0; i < 40 && !endpoint; i++) {
            engine.accept(silence, silence.length);
            partial = engine.partial();
            if (engine.endpoint()) {
                endpoint = true;
            }
        }
        String finished = engine.finishUtterance();
        String text = finished == null || finished.trim().isEmpty() ? partial : finished.trim();
        return new PhraseResult(loaded, decoded, endpoint, text);
    }

    public static boolean heard(String text, String expected) {
        String got = PhraseSplit.normalize(text);
        String want = PhraseSplit.normalize(expected);
        return !want.isEmpty() && got.contains(want);
    }
}
