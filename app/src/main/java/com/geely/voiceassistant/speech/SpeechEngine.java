package com.geely.voiceassistant.speech;

import java.util.List;

/** One recognition engine. Screens and modules never see sherpa-onnx or Vosk types. */
public interface SpeechEngine {
    String id();

    boolean start();

    void setVocabulary(List<String> phrases);

    void accept(short[] pcm, int count);

    String partial();

    String finishUtterance();

    boolean endpoint();

    void resetUtterance();

    void stop();

    boolean ready();

    String status();
}
