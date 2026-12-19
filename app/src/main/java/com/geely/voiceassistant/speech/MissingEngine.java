package com.geely.voiceassistant.speech;

final class MissingEngine implements SpeechEngine {
    private final String reason;

    MissingEngine(String reason) {
        this.reason = reason;
    }

    @Override
    public String id() {
        return "missing";
    }

    @Override
    public boolean start() {
        return false;
    }

    @Override
    public void accept(short[] pcm, int count) {
    }

    @Override
    public String partial() {
        return "";
    }

    @Override
    public String finishUtterance() {
        return "";
    }

    @Override
    public boolean endpoint() {
        return false;
    }

    @Override
    public void resetUtterance() {
    }

    @Override
    public void stop() {
    }

    @Override
    public boolean ready() {
        return false;
    }

    @Override
    public String status() {
        return reason;
    }
}
