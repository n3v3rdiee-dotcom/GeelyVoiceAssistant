package com.geely.voiceassistant.voice;

import android.media.AudioRecordingConfiguration;
import java.util.List;
import com.geely.voiceassistant.BuildConfig;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.os.SystemClock;
import android.util.Log;

/** Single 16 kHz mono capture. A second recorder is never opened beside this one. */
public final class MicCapture {
    private static final String TAG = "GvaMic";
    private AudioRecord record;
    private final CaptureRead.Source source = (buffer, offset, length) ->
            record.read(buffer, offset, length, AudioRecord.READ_NON_BLOCKING);
    private static final CaptureRead.Clock CLOCK = new CaptureRead.Clock() {
        public long now() { return SystemClock.elapsedRealtime(); }
        public void pause(long millis) throws InterruptedException { Thread.sleep(millis); }
    };
    private NoiseSuppressor suppressor;
    private AcousticEchoCanceler canceler;
    private boolean reopenedThisSilence;
    private short[] discardBuffer;
    private final MicRetry retry = new MicRetry();
    private int lastRead;
    private int lastRecordingState = AudioRecord.RECORDSTATE_STOPPED;
    private int zeroBuffers;
    private long signalBuffers;
    private boolean failed;
    private String failure = "";
    private PcmStats lastStats = PcmStats.EMPTY;
    private final PcmRing ring = BuildConfig.DEBUG ? new PcmRing(16000 * 3) : null;

    public boolean open(boolean noise, boolean echo) {
        if (recording()) {
            return true;
        }
        long now = SystemClock.elapsedRealtime();
        if (!retry.allow(now)) {
            return false;
        }
        close();
        int min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int buffer = Math.max(min, 16000);
        try {
            record = new AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    16000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    buffer);
            if (record.getState() != AudioRecord.STATE_INITIALIZED) {
                Log.w(TAG, "microphone open failed: state=" + record.getState());
                fail("Микрофон не открылся", now);
                return false;
            }
            if (noise && NoiseSuppressor.isAvailable()) {
                suppressor = NoiseSuppressor.create(record.getAudioSessionId());
            }
            if (echo && AcousticEchoCanceler.isAvailable()) {
                canceler = AcousticEchoCanceler.create(record.getAudioSessionId());
            }
            record.startRecording();
            lastRecordingState = record.getRecordingState();
            if (lastRecordingState != AudioRecord.RECORDSTATE_RECORDING) {
                Log.w(TAG, "microphone start failed: recordingState=" + lastRecordingState);
                fail("Микрофон не начал запись", now);
                return false;
            }
            failed = false;
            failure = "";
            lastRead = 0;
            retry.ok();
            Log.i(TAG, "recording state=" + lastRecordingState);
            return true;
        } catch (SecurityException error) {
            Log.w(TAG, "microphone permission missing", error);
            fail("Нет разрешения на микрофон", now);
            return false;
        } catch (RuntimeException error) {
            Log.w(TAG, "microphone open failed", error);
            fail("Микрофон не открылся", now);
            return false;
        }
    }

    public int read(short[] buffer) {
        if (record == null) {
            lastRead = AudioRecord.ERROR_INVALID_OPERATION;
            if (!failed) {
                fail("Микрофон не открыт", SystemClock.elapsedRealtime());
            }
            return lastRead;
        }
        int read;
        try {
            read = CaptureRead.frame(buffer, source, CLOCK);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return 0;
        } catch (RuntimeException error) {
            Log.w(TAG, "microphone read failed", error);
            lastRead = AudioRecord.ERROR_INVALID_OPERATION;
            fail("Чтение микрофона сорвалось", SystemClock.elapsedRealtime());
            return lastRead;
        }
        lastRead = read;
        try {
            lastRecordingState = record.getRecordingState();
        } catch (RuntimeException ignored) {
            lastRecordingState = AudioRecord.RECORDSTATE_STOPPED;
        }
        if (read < 0) {
            Log.w(TAG, "microphone read error=" + read + " recordingState=" + lastRecordingState);
            fail(readReason(read), SystemClock.elapsedRealtime());
            return read;
        }
        if (lastRecordingState != AudioRecord.RECORDSTATE_RECORDING) {
            fail("Микрофон перестал писать", SystemClock.elapsedRealtime());
            return AudioRecord.ERROR_INVALID_OPERATION;
        }
        lastStats = PcmStats.of(buffer, read);
        if (ring != null) {
            ring.add(buffer, read);
        }
        if (lastStats.zero) {
            zeroBuffers++;
        } else if (read > 0) {
            signalBuffers++;
        }
        return read;
    }

    /** Called only by the capture worker, after TTS completes. */
    public void discardSpokenReply() {
        if (record == null || !recording()) return;
        try {
            if (discardBuffer == null) discardBuffer = new short[1600];
            int read = CaptureRead.discardQueued(source, discardBuffer, record.getBufferSizeInFrames());
            if (read < 0) fail(readReason(read), SystemClock.elapsedRealtime());
        } catch (RuntimeException error) {
            Log.w(TAG, "Cannot discard queued speech", error);
        }
    }

    public boolean silenced(List<AudioRecordingConfiguration> configs) {
        if (record == null) {
            return true;
        }
        try {
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                return true;
            }
            boolean silenced = CabinMicPolicy.captureSilenced(configs, record.getAudioSessionId());
            if (!silenced) {
                reopenedThisSilence = false;
            }
            return silenced;
        } catch (RuntimeException error) {
            return true;
        }
    }

    /** Reopens once for this silence episode. A still-silenced session is left alone. */
    public boolean reopenOnce(boolean noise, boolean echo) {
        if (reopenedThisSilence) {
            return record != null && record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING;
        }
        reopenedThisSilence = true;
        Log.i(TAG, "reopening cabin mic after silence");
        close();
        return open(noise, echo);
    }

    public boolean recording() {
        return !failed
                && record != null
                && lastRecordingState == AudioRecord.RECORDSTATE_RECORDING
                && lastRead >= 0;
    }

    public String failureReason() {
        return failure;
    }

    public int lastRead() {
        return lastRead;
    }

    public int recordingState() {
        return lastRecordingState;
    }

    public int rms() {
        return lastStats.rms;
    }

    public int peak() {
        return lastStats.peak;
    }

    public PcmStats stats() {
        return lastStats;
    }

    public short[] recentPcm() {
        return ring == null ? new short[0] : ring.copy();
    }

    public String diagnostic(String partial, boolean wakeMatch) {
        return "recordingState=" + lastRecordingState
                + " read=" + lastRead
                + " rms=" + lastStats.rms
                + " peak=" + lastStats.peak
                + " min=" + lastStats.min
                + " max=" + lastStats.max
                + " mean=" + lastStats.mean
                + " clipped=" + lastStats.clipped
                + " zeroCross=" + lastStats.zeroCross
                + " zeroBuffers=" + zeroBuffers
                + " signalBuffers=" + signalBuffers
                + " partial=" + (partial == null ? "" : partial)
                + " wakeMatch=" + wakeMatch;
    }

    public void close() {
        if (suppressor != null) {
            try { suppressor.release(); } catch (RuntimeException error) { Log.w(TAG, "NS release failed", error); }
            suppressor = null;
        }
        if (canceler != null) {
            try { canceler.release(); } catch (RuntimeException error) { Log.w(TAG, "AEC release failed", error); }
            canceler = null;
        }
        if (record != null) {
            try {
                record.stop();
            } catch (RuntimeException ignored) {
            }
            try { record.release(); } catch (RuntimeException error) { Log.w(TAG, "Recorder release failed", error); }
            record = null;
        }
        lastRecordingState = AudioRecord.RECORDSTATE_STOPPED;
    }

    private void fail(String reason, long now) {
        failed = true;
        failure = reason == null || reason.isEmpty() ? "Микрофон не пишет" : reason;
        retry.fail(now);
        close();
    }

    public static String readReason(int read) {
        if (read == AudioRecord.ERROR_DEAD_OBJECT) {
            return "Микрофон оборвался";
        }
        if (read == AudioRecord.ERROR_INVALID_OPERATION) {
            return "Микрофон не готов к чтению";
        }
        if (read == AudioRecord.ERROR_BAD_VALUE) {
            return "Микрофон получил неверный буфер";
        }
        return "Ошибка чтения микрофона " + read;
    }
}
