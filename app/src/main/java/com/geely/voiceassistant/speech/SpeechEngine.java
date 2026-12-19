package com.geely.voiceassistant.speech;

/** One recognition engine. Screens and modules never see sherpa-onnx types. */
public interface SpeechEngine {
    String id();

    boolean start();

    void accept(short[] pcm, int count);

    String partial();

    String finishUtterance();

    boolean endpoint();

    void resetUtterance();

    void stop();

    boolean ready();

    String status();
}
