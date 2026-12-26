package com.geely.voiceassistant.speech;

import android.content.res.AssetManager;
import com.geely.voiceassistant.BuildConfig;
import com.geely.voiceassistant.Diagnostics;
import com.k2fsa.sherpa.onnx.EndpointConfig;
import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OnlineModelConfig;
import com.k2fsa.sherpa.onnx.OnlineRecognizer;
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OnlineStream;
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig;

/** Streaming Zipformer Russian int8. */
final class SherpaEngine implements SpeechEngine {
    private final AssetManager assets;
    private OnlineRecognizer recognizer;
    private OnlineStream stream;
    private boolean fresh;
    private Rejection lastReview = Rejection.NONE;
    @Override public Rejection lastRejection() { return lastReview; }
    private final SpeechReview review = new SpeechReview();
    // The native decoder reads the complete array. Keep the normal frame separate
    // so a longer wake prefix cannot evict it or leak samples into the next frame.
    private final float[] frame = new float[1600];
    private float[] prefix;
    private String lastPartial = "";
    private String lastError = "Движок sherpa-onnx ещё не запущен";

    SherpaEngine(AssetManager assets) {
        this.assets = assets;
    }

    @Override
    public String id() {
        return "sherpa";
    }

    @Override
    public synchronized boolean start() {
        stop();
        if (BuildConfig.DEBUG) DecodeStats.reset();
        try {
            FeatureConfig features = new FeatureConfig();
            features.setSampleRate(16000);
            features.setFeatureDim(80);

            OnlineTransducerModelConfig transducer = new OnlineTransducerModelConfig();
            transducer.setEncoder("sherpa-ru/encoder.int8.onnx");
            transducer.setDecoder("sherpa-ru/decoder.onnx");
            transducer.setJoiner("sherpa-ru/joiner.int8.onnx");

            OnlineModelConfig model = new OnlineModelConfig();
            model.setTransducer(transducer);
            model.setTokens("sherpa-ru/tokens.txt");
            model.setNumThreads(2);
            model.setProvider("cpu");
            model.setModelType("zipformer2");
            model.setModelingUnit("bpe");
            model.setBpeVocab("sherpa-ru/bpe.model");

            OnlineRecognizerConfig config = new OnlineRecognizerConfig();
            config.setFeatConfig(features);
            config.setModelConfig(model);
            EndpointConfig endpoints = new EndpointConfig();
            // Do not cut the first word when a new phrase starts near a silence boundary.
            // Rule 3 still bounds an empty stream to 20 s.
            endpoints.getRule1().setMustContainNonSilence(true);
            // Shorter values split «включи кондиционер». 0.65 s keeps that phrase
            // together and still closes sooner than the previous 0.85 s.
            endpoints.getRule1().setMinTrailingSilence(0.70f);
            endpoints.getRule2().setMinTrailingSilence(0.65f);
            config.setEndpointConfig(endpoints);
            config.setEnableEndpoint(true);
            config.setDecodingMethod("greedy_search");

            recognizer = new OnlineRecognizer(assets, config);
            resetUtterance();
            lastError = "sherpa-onnx готов";
            return true;
        } catch (Throwable error) {
            lastError = "sherpa-onnx не запустился: " + error.getMessage();
            stop();
            return false;
        }
    }

    @Override
    public synchronized void accept(short[] pcm, int count) {
        if (recognizer == null || stream == null || pcm == null || count <= 0) {
            return;
        }
        long started = BuildConfig.DEBUG ? System.nanoTime() : 0;
        if (fresh && SpeechReview.silent(pcm, count)) return;
        review.add(pcm, count);
        // acceptWaveform uses the array length, so the reused buffer must match this read.
        float[] samples = frame;
        if (count != frame.length) {
            if (prefix == null || prefix.length != count) prefix = new float[count];
            samples = prefix;
        }
        for (int i = 0; i < count; i++) {
            samples[i] = pcm[i] / 32768f;
        }
        fresh = false;
        stream.acceptWaveform(samples, 16000);
        while (recognizer.isReady(stream)) {
            recognizer.decode(stream);
        }
        lastPartial = text();
        if (BuildConfig.DEBUG) DecodeStats.frame(count, System.nanoTime() - started);
    }

    @Override
    public String partial() {
        return lastPartial;
    }

    @Override
    public synchronized String finishUtterance() {
        if (stream != null) {
            fresh = false;
            stream.inputFinished();
            while (recognizer != null && recognizer.isReady(stream)) {
                recognizer.decode(stream);
            }
        }
        String result = text();
        resetUtterance();
        return result;
    }

    @Override
    public synchronized String finishReviewed(String wake) {
        long started = BuildConfig.DEBUG ? System.nanoTime() : 0;
        lastReview = Rejection.NONE;
        if (stream == null) return "";
        try {
            stream.inputFinished();
            while (recognizer.isReady(stream)) recognizer.decode(stream);
            String result = review.finish(text(), wake, this::alternate);
            lastReview = review.rejection;
            if (BuildConfig.DEBUG) DecodeStats.finish(System.nanoTime() - started, review.retried, lastReview);
            if (review.retried) Diagnostics.record(Diagnostics.Event.ASR_RECHECK);
            return result;
        } finally {
            fresh = false;
            resetUtterance();
        }
    }

    private String alternate(float[] pcm) {
        long start = BuildConfig.DEBUG ? System.nanoTime() : 0;
        try {
            return decodeWindow(pcm);
        } catch (RuntimeException unavailable) {
            Diagnostics.record(Diagnostics.Event.ENGINE_ERROR);
            return "";
        } finally {
            if (BuildConfig.DEBUG) DecodeStats.verification(System.nanoTime() - start);
        }
    }

    private String decodeWindow(float[] pcm) {
        OnlineStream other = recognizer.createStream("");
        try {
            other.acceptWaveform(pcm, 16000);
            other.inputFinished();
            while (recognizer.isReady(other)) recognizer.decode(other);
            return recognizer.getResult(other).getText();
        } finally {
            other.release();
        }
    }

    @Override
    public synchronized boolean endpoint() {
        return recognizer != null && stream != null
                && (recognizer.isEndpoint(stream) || review.shortPause(lastPartial))
                && review.complete(lastPartial);
    }

    @Override
    public synchronized void resetUtterance() {
        review.reset();
        lastPartial = "";
        // finishUtterance and the session cleanup can reset the same stream in succession.
        if (recognizer == null || (stream != null && fresh)) return;
        // InputFinished permanently closes a stream. The next utterance needs a new one.
        releaseStream();
        stream = recognizer.createStream("");
        fresh = true;
    }

    private void releaseStream() {
        OnlineStream old = stream;
        stream = null;
        fresh = false;
        if (old != null) old.release();
    }

    @Override
    public synchronized void stop() {
        OnlineRecognizer previous = recognizer;
        recognizer = null;
        review.reset();
        prefix = null;
        try {
            releaseStream();
        } catch (RuntimeException | LinkageError failure) {
            android.util.Log.w("GvaEngine", "Stream release failed", failure);
        } finally {
            if (previous != null) {
                try { previous.release(); }
                catch (RuntimeException | LinkageError failure) {
                    android.util.Log.w("GvaEngine", "Recognizer release failed", failure);
                }
            }
        }
    }

    @Override
    public boolean ready() {
        return recognizer != null && stream != null;
    }

    @Override
    public String status() {
        return lastError;
    }

    private String text() {
        if (recognizer == null || stream == null) {
            return "";
        }
        String value = recognizer.getResult(stream).getText();
        return value == null ? "" : value.trim();
    }
}
