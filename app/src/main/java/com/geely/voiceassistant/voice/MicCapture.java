package com.geely.voiceassistant.voice;

import android.media.AudioRecordingConfiguration;
import java.util.List;
import com.geely.voiceassistant.BuildConfig;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.media.audiofx.AudioEffect;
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
    private final EffectControl ns = new EffectControl();
    private final EffectControl aec = new EffectControl();
    private final EffectControl.Factory noiseFactory = () -> wrap(NoiseSuppressor.isAvailable()
            ? NoiseSuppressor.create(record.getAudioSessionId()) : null);
    private final EffectControl.Factory echoFactory = () -> wrap(AcousticEchoCanceler.isAvailable()
            ? AcousticEchoCanceler.create(record.getAudioSessionId()) : null);
    private static volatile String effects = "Микрофон не активен";
    private static volatile String levels = "";
    private long reads, shortReads, samples, clipped;
    private long lastFrame, longGaps, maxGap, nextRecovery;
    private int emptyReads;
    public void checkAfterInterruption() { nextRecovery = 0; }
    private final LevelWindow background = BuildConfig.DEBUG ? new LevelWindow() : null;

    private static EffectControl.Device wrap(AudioEffect effect) {
        if (effect == null) return null;
        return new EffectControl.Device() {
            public boolean controlled() { return effect.hasControl(); }
            public boolean enabled() { return effect.getEnabled(); }
            public boolean set(boolean value) { return effect.setEnabled(value) == AudioEffect.SUCCESS; }
            public void release() { effect.release(); }
        };
    }

    private static volatile boolean requested;
    private int noiseSetting = -1, echoSetting = -1;

    public static String effectStatus() {
        requested = true;
        return effects + levels;
    }

    public void updateEffects(int noise, int echo) {
        long now = SystemClock.elapsedRealtime();
        boolean unchanged = noise == noiseSetting && echo == echoSetting;
        if (unchanged && now >= nextRecovery) {
            ns.restore();
            aec.restore();
        } else if (!requested && unchanged) return;
        if (!unchanged || now >= nextRecovery) nextRecovery = now + 30000;
        requested = false;
        noiseSetting = noise;
        echoSetting = echo;
        ns.apply(noise, noiseFactory);
        aec.apply(echo, echoFactory);
        ns.refresh();
        aec.refresh();
        effects = "Шумоподавление — " + ns.status() + "\nЭхоподавление — " + aec.status();
        if (BuildConfig.DEBUG && samples > 0) {
            levels = "\nRMS " + lastStats.rms + " · пик " + lastStats.peak
                    + " · клиппинг " + (10000L * clipped / samples) / 100.0 + "%"
                    + "\nНеполные чтения " + shortReads + " из " + reads + background.summary()
                    + "\nИнтервалы >250 мс " + longGaps + " · максимум " + maxGap
                    + " мс · пустые чтения подряд " + emptyReads;
        }
    }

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

    public boolean open(int noise, int echo) {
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
            updateEffects(noise, echo);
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
        if (BuildConfig.DEBUG) {
            long now = SystemClock.elapsedRealtime();
            if (lastFrame > 0) {
                maxGap = Math.max(maxGap, now - lastFrame);
                if (now - lastFrame > 250) longGaps++;
            }
            lastFrame = now;
            emptyReads = read == 0 ? emptyReads + 1 : 0;
            reads++;
            if (read > 0) background.add(lastStats.rms);
            if (read < buffer.length) shortReads++;
            samples += read;
            clipped += lastStats.clipped;
        }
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
    public boolean reopenOnce(int noise, int echo) {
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
        noiseSetting = echoSetting = -1;
        ns.close();
        aec.close();
        effects = "Микрофон не активен";
        levels = "";
        if (background != null) background.clear();
        lastFrame = longGaps = maxGap = emptyReads = 0;
        reads = shortReads = samples = clipped = 0;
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
