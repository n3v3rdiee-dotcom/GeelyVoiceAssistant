package com.geely.voiceassistant.voice;

/** Live mic and recognition chain. Speech text is stored, and screens hide it outside debug. */
public final class VoiceChain {
    public static final class Snapshot {
        public final boolean workerAlive;
        public final boolean modelLoaded;
        public final boolean micOpen;
        public final boolean fedToEngine;
        public final boolean wakeMatch;
        public final int lastRead;
        public final int recordingState;
        public final int rms;
        public final int peak;
        public final int sampleMin;
        public final int sampleMax;
        public final int sampleMean;
        public final int clipped;
        public final int zeroCross;
        public final String micFailure;
        public final String engineStatus;
        public final int decodeBuffers;
        public final boolean endpointSeen;
        public final boolean finalSeen;
        public final String partial;
        public final String lastFinal;
        public final String liveDumpText;

        Snapshot(
                boolean workerAlive,
                boolean modelLoaded,
                boolean micOpen,
                boolean fedToEngine,
                boolean wakeMatch,
                int lastRead,
                int recordingState,
                int rms,
                int peak,
                int sampleMin,
                int sampleMax,
                int sampleMean,
                int clipped,
                int zeroCross,
                String micFailure,
                String engineStatus,
                int decodeBuffers,
                boolean endpointSeen,
                boolean finalSeen,
                String partial,
                String lastFinal,
                String liveDumpText) {
            this.workerAlive = workerAlive;
            this.modelLoaded = modelLoaded;
            this.micOpen = micOpen;
            this.fedToEngine = fedToEngine;
            this.wakeMatch = wakeMatch;
            this.lastRead = lastRead;
            this.recordingState = recordingState;
            this.rms = rms;
            this.peak = peak;
            this.sampleMin = sampleMin;
            this.sampleMax = sampleMax;
            this.sampleMean = sampleMean;
            this.clipped = clipped;
            this.zeroCross = zeroCross;
            this.micFailure = micFailure == null ? "" : micFailure;
            this.engineStatus = engineStatus == null ? "" : engineStatus;
            this.decodeBuffers = decodeBuffers;
            this.endpointSeen = endpointSeen;
            this.finalSeen = finalSeen;
            this.partial = partial == null ? "" : partial;
            this.lastFinal = lastFinal == null ? "" : lastFinal;
            this.liveDumpText = liveDumpText == null ? "" : liveDumpText;
        }
    }

    private static boolean workerAlive;
    private static boolean modelLoaded;
    private static boolean micOpen;
    private static boolean fedToEngine;
    private static boolean wakeMatch;
    private static int lastRead;
    private static int recordingState;
    private static int rms;
    private static int peak;
    private static int sampleMin;
    private static int sampleMax;
    private static int sampleMean;
    private static int clipped;
    private static int zeroCross;
    private static String micFailure = "";
    private static String engineStatus = "";
    private static int decodeBuffers;
    private static boolean endpointSeen;
    private static boolean finalSeen;
    private static String partial = "";
    private static String lastFinal = "";
    private static String liveDumpText = "";

    private VoiceChain() {
    }

    public static synchronized void noteWorker(boolean alive) {
        workerAlive = alive;
        if (!alive) {
            noteMic(false, 0, 0, 0, 0, "");
            noteModel(false, "");
            fedToEngine = wakeMatch = endpointSeen = finalSeen = false;
            decodeBuffers = 0;
            partial = lastFinal = liveDumpText = "";
        }
    }

    public static synchronized void noteModel(boolean loaded, String status) {
        modelLoaded = loaded;
        engineStatus = status == null ? "" : status;
    }

    public static synchronized void noteMic(
            boolean open,
            int read,
            int state,
            int levelRms,
            int levelPeak,
            String failure,
            PcmStats stats) {
        micOpen = open;
        lastRead = read;
        recordingState = state;
        rms = open && read > 0 ? levelRms : 0;
        peak = open && read > 0 ? levelPeak : 0;
        micFailure = failure == null ? "" : failure;
        if (open && read > 0 && stats != null) {
            sampleMin = stats.min;
            sampleMax = stats.max;
            sampleMean = stats.mean;
            clipped = stats.clipped;
            zeroCross = stats.zeroCross;
        } else {
            sampleMin = sampleMax = sampleMean = clipped = zeroCross = 0;
        }
    }

    public static synchronized void noteMic(boolean open, int read, int state, int levelRms, int levelPeak, String failure) {
        noteMic(open, read, state, levelRms, levelPeak, failure, null);
    }

    public static synchronized void noteDecode(String text, boolean endpoint) {
        decodeBuffers++;
        fedToEngine = true;
        if (text != null) {
            partial = text;
        }
        if (endpoint) {
            endpointSeen = true;
        }
    }

    public static synchronized void noteWake(boolean matched) {
        wakeMatch = matched;
    }

    public static synchronized void noteFinal(String text) {
        finalSeen = true;
        lastFinal = text == null ? "" : text;
        partial = "";
    }

    public static synchronized void noteLiveDump(String text) {
        liveDumpText = text == null ? "" : text;
    }

    public static synchronized int currentRms() { return rms; }

    public static synchronized Snapshot snapshot() {
        return new Snapshot(
                workerAlive,
                modelLoaded,
                micOpen,
                fedToEngine,
                wakeMatch,
                lastRead,
                recordingState,
                rms,
                peak,
                sampleMin,
                sampleMax,
                sampleMean,
                clipped,
                zeroCross,
                micFailure,
                engineStatus,
                decodeBuffers,
                endpointSeen,
                finalSeen,
                partial,
                lastFinal,
                liveDumpText);
    }
}
