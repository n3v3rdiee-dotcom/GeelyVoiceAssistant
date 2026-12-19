package com.geely.voiceassistant.voice;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.util.Log;

/** Single 16 kHz mono capture. A second recorder is never opened beside this one. */
public final class MicCapture {
    private static final String TAG = "GvaMic";
    private AudioRecord record;
    private NoiseSuppressor suppressor;
    private AcousticEchoCanceler canceler;
    private boolean reopenedThisSilence;

    public boolean open(boolean noise, boolean echo) {
        if (record != null && record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
            return true;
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
                close();
                return false;
            }
            if (noise && NoiseSuppressor.isAvailable()) {
                suppressor = NoiseSuppressor.create(record.getAudioSessionId());
            }
            if (echo && AcousticEchoCanceler.isAvailable()) {
                canceler = AcousticEchoCanceler.create(record.getAudioSessionId());
            }
            record.startRecording();
            return true;
        } catch (RuntimeException error) {
            Log.w(TAG, "microphone open failed", error);
            close();
            return false;
        }
    }

    public int read(short[] buffer) {
        if (record == null) {
            return -1;
        }
        return record.read(buffer, 0, buffer.length);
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
    }
}
