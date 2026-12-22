package com.geely.voiceassistant.speech;

/** One recognition engine. Screens and modules never see sherpa-onnx types. */
public interface SpeechEngine {
    enum Rejection { NONE, CANCELLED, CONFLICT, UNVERIFIED }

    default Rejection lastRejection() { return Rejection.NONE; }

    String id();

    boolean start();

    void accept(short[] pcm, int count);

    String partial();

    String finishUtterance();

    default String finishReviewed(String wake) { return finishUtterance(); }

    boolean endpoint();

    void resetUtterance();

    void stop();

    boolean ready();

    String status();
}
