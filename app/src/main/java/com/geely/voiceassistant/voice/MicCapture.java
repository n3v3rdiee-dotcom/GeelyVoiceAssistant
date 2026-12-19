package com.geely.voiceassistant.voice;

import android.content.Context;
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
    private NoiseSuppressor suppressor;
    private AcousticEchoCanceler canceler;
    private boolean reopenedThisSilence;
    private final MicRetry retry = new MicRetry();
    private int lastRead;
    private int lastRecordingState = AudioRecord.RECORDSTATE_STOPPED;
    private int zeroBuffers;
    private MicLevel lastLevel = new MicLevel(0, 0, true);

    public boolean open(boolean noise, boolean echo) {
        if (record != null && record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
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
                close();
                retry.fail(now);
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
                close();
                retry.fail(now);
                return false;
            }
            retry.ok();
            Log.i(TAG, "recording state=" + lastRecordingState);
            return true;
        } catch (SecurityException error) {
            Log.w(TAG, "microphone permission missing", error);
            close();
            retry.fail(now);
            return false;
        } catch (RuntimeException error) {
            Log.w(TAG, "microphone open failed", error);
            close();
            retry.fail(now);
            return false;
        }
    }

    public int read(short[] buffer) {
        if (record == null) {
            lastRead = AudioRecord.ERROR_INVALID_OPERATION;
            return lastRead;
        }
        int read;
        try {
            read = record.read(buffer, 0, buffer.length);
        } catch (RuntimeException error) {
            Log.w(TAG, "microphone read failed", error);
            lastRead = AudioRecord.ERROR_INVALID_OPERATION;
            return lastRead;
        }
        lastRead = read;
        try {
            lastRecordingState = record.getRecordingState();
        } catch (RuntimeException ignored) {
            lastRecordingState = AudioRecord.RECORDSTATE_STOPPED;
        }
        if (read == AudioRecord.ERROR_DEAD_OBJECT) {
            Log.w(TAG, "microphone dead object, recordingState=" + lastRecordingState);
            retry.fail(SystemClock.elapsedRealtime());
            close();
            return read;
        }
        if (read < 0) {
            Log.w(TAG, "microphone read error=" + read + " recordingState=" + lastRecordingState);
            return read;
        }
        lastLevel = MicLevel.of(buffer, read);
        if (lastLevel.zero) {
            zeroBuffers++;
        }
        return read;
    }

    public boolean silenced(Context context) {
        if (record == null) {
            return true;
        }
        try {
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                return true;
            }
            boolean silenced = CabinMicPolicy.captureSilenced(context, record.getAudioSessionId());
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
        return open(noise, echo);
    }

    public boolean recording() {
        return record != null && lastRecordingState == AudioRecord.RECORDSTATE_RECORDING;
    }

    public String diagnostic(String partial, boolean wakeMatch) {
        return "recordingState=" + lastRecordingState
                + " read=" + lastRead
                + " rms=" + lastLevel.rms
                + " peak=" + lastLevel.peak
                + " zeroBuffers=" + zeroBuffers
                + " partial=" + (partial == null ? "" : partial)
                + " wakeMatch=" + wakeMatch;
    }

    public void close() {
        if (suppressor != null) {
            suppressor.release();
            suppressor = null;
        }
        if (canceler != null) {
            canceler.release();
            canceler = null;
        }
        if (record != null) {
            try {
                record.stop();
            } catch (RuntimeException ignored) {
            }
            record.release();
            record = null;
        }
        lastRecordingState = AudioRecord.RECORDSTATE_STOPPED;
    }
}
