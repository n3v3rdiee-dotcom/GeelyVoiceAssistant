package com.geely.voiceassistant.speech;

/**
 * Holds one Vosk utterance. acceptWaveForm already consumes the final result,
 * so the saved text is reused and getResult is not called again.
 */
public final class VoskPhrase {
    public interface Source {
        boolean acceptWaveForm(byte[] pcm, int length);

        String resultJson();

        String partialJson();

        String finalJson();

        void reset();
    }

    private String partial = "";
    private String savedFinal = "";
    private boolean ended;

    public void accept(Source source, byte[] pcm, int length) {
        if (source == null || pcm == null || length <= 0) {
            return;
        }
        if (source.acceptWaveForm(pcm, length)) {
            savedFinal = jsonText(source.resultJson(), "text");
            partial = savedFinal;
            ended = true;
        } else if (!ended) {
            partial = jsonText(source.partialJson(), "partial");
        }
    }

    public String partial() {
        return partial;
    }

    public boolean endpoint() {
        return ended;
    }

    public String finish(Source source) {
        String text = savedFinal;
        if (!ended && source != null) {
            text = jsonText(source.finalJson(), "text");
        }
        reset(source);
        return text == null ? "" : text;
    }

    public void reset(Source source) {
        partial = "";
        savedFinal = "";
        ended = false;
        if (source != null) {
            source.reset();
        }
    }

    static String jsonText(String json, String key) {
        if (json == null || json.isEmpty() || key == null || key.isEmpty()) {
            return "";
        }
        String needle = "\"" + key + "\"";
        int keyAt = json.indexOf(needle);
        if (keyAt < 0) {
            return "";
        }
        int colon = json.indexOf(':', keyAt + needle.length());
        if (colon < 0) {
            return "";
        }
        int start = json.indexOf('"', colon + 1);
        if (start < 0) {
            return "";
        }
        int end = json.indexOf('"', start + 1);
        if (end < 0) {
            return "";
        }
        return json.substring(start + 1, end).trim();
    }
}
