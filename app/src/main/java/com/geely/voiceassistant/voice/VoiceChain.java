package com.geely.voiceassistant.voice;

/** Live mic and recognition chain. Speech text is stored, and screens hide it outside debug. */
public final class VoiceChain {
    public static final class Snapshot {
        public final boolean workerAlive;
        public final boolean modelLoaded;
        public final boolean micOpen;
        public final int lastRead;
        public final int recordingState;
        public final int rms;
        public final int peak;
        public final String micFailure;
        public final String engineStatus;
        public final int decodeBuffers;
        public final boolean endpointSeen;
        public final boolean finalSeen;
        public final String partial;
        public final String lastFinal;

        Snapshot(
                boolean workerAlive,
                boolean modelLoaded,
                boolean micOpen,
                int lastRead,
                int recordingState,
                int rms,
                int peak,
                String micFailure,
                String engineStatus,
                int decodeBuffers,
                boolean endpointSeen,
                boolean finalSeen,
                String partial,
                String lastFinal) {
            this.workerAlive = workerAlive;
            this.modelLoaded = modelLoaded;
            this.micOpen = micOpen;
            this.lastRead = lastRead;
            this.recordingState = recordingState;
            this.rms = rms;
            this.peak = peak;
            this.micFailure = micFailure == null ? "" : micFailure;
            this.engineStatus = engineStatus == null ? "" : engineStatus;
            this.decodeBuffers = decodeBuffers;
            this.endpointSeen = endpointSeen;
            this.finalSeen = finalSeen;
            this.partial = partial == null ? "" : partial;
            this.lastFinal = lastFinal == null ? "" : lastFinal;
        }
    }

    private static boolean workerAlive;
    private static boolean modelLoaded;
    private static boolean micOpen;
    private static int lastRead;
    private static int recordingState;
    private static int rms;
    private static int peak;
    private static String micFailure = "";
    private static String engineStatus = "";
    private static int decodeBuffers;
    private static boolean endpointSeen;
    private static boolean finalSeen;
    private static String partial = "";
    private static String lastFinal = "";

    private VoiceChain() {
    }

    public static synchronized void noteWorker(boolean alive) {
        workerAlive = alive;
    }

    public static synchronized void noteModel(boolean loaded, String status) {
        modelLoaded = loaded;
        engineStatus = status == null ? "" : status;
    }

    public static synchronized void noteMic(boolean open, int read, int state, int levelRms, int levelPeak, String failure) {
        micOpen = open;
        lastRead = read;
        recordingState = state;
        rms = levelRms;
        peak = levelPeak;
        micFailure = failure == null ? "" : failure;
    }

    public static synchronized void noteDecode(String text, boolean endpoint) {
        decodeBuffers++;
        if (text != null) {
            partial = text;
        }
        if (endpoint) {
            endpointSeen = true;
        }
    }

    public static synchronized void noteFinal(String text) {
        finalSeen = true;
        lastFinal = text == null ? "" : text;
        partial = "";
    }

    public static synchronized Snapshot snapshot() {
        return new Snapshot(
                workerAlive,
                modelLoaded,
                micOpen,
                lastRead,
                recordingState,
                rms,
                peak,
                micFailure,
                engineStatus,
                decodeBuffers,
                endpointSeen,
                finalSeen,
                partial,
                lastFinal);
    }
}
