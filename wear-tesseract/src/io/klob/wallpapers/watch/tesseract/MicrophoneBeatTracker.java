package io.klob.wallpapers.watch.tesseract;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;
import android.util.Log;

/** Streams watch microphone PCM into BassPulse (bass and lower kick harmonics) without saving audio. */
final class MicrophoneBeatTracker {
    private static final String TAG = "RgbTesseract";
    private static final int SAMPLE_RATE = 16_000;
    private static final int BLOCK_SIZE = 256;

    private final Context context;
    private final BassPulse pulses;
    private CaptureWorker worker;

    MicrophoneBeatTracker(Context context, BassPulse pulses) {
        this.context = context.getApplicationContext();
        this.pulses = pulses;
    }

    synchronized void start() {
        if (worker != null) return;
        CaptureWorker next = new CaptureWorker();
        worker = next;
        Thread thread = new Thread(next, "TesseractBassMic");
        thread.setDaemon(true);
        thread.start();
    }

    synchronized void stop() {
        if (worker != null) {
            worker.active = false;
            worker = null;
        }
        pulses.reset();
    }

    synchronized boolean recording() {
        return worker != null && worker.recording;
    }

    synchronized boolean failed() {
        return worker != null && worker.failed;
    }

    private AudioRecord openRecorder() {
        AudioManager audio = context.getSystemService(AudioManager.class);
        boolean unprocessed = audio != null
                && "true".equals(audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED));
        int[] sources = unprocessed
                ? new int[] {
                        MediaRecorder.AudioSource.UNPROCESSED,
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        MediaRecorder.AudioSource.MIC
                }
                : new int[] {
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        MediaRecorder.AudioSource.MIC
                };

        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        int bufSize = Math.max(minBuf > 0 ? minBuf : BLOCK_SIZE * 4, BLOCK_SIZE * 4);
        AudioFormat format = new AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build();

        for (int source : sources) {
            AudioRecord candidate = null;
            try {
                candidate = new AudioRecord.Builder()
                        .setAudioSource(source)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(bufSize)
                        .build();
                if (candidate.getState() == AudioRecord.STATE_INITIALIZED) {
                    return candidate;
                }
            } catch (RuntimeException ignored) {
            }
            if (candidate != null) candidate.release();
        }
        return null;
    }

    private final class CaptureWorker implements Runnable {
        volatile boolean active = true;
        volatile boolean recording;
        volatile boolean failed;

        @Override
        public void run() {
            try {
                capture();
            } catch (RuntimeException e) {
                Log.w(TAG, "Watch microphone unavailable", e);
            } finally {
                synchronized (MicrophoneBeatTracker.this) {
                    recording = false;
                    failed = active;
                    if (worker == this) pulses.reset();
                }
            }
        }

        private void capture() {
            AudioRecord recorder = openRecorder();
            if (recorder == null) {
                Log.w(TAG, "Unable to initialize watch microphone");
                return;
            }
            try {
                if (!active) return;
                recorder.startRecording();
                if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                    Log.w(TAG, "Watch microphone failed to start recording");
                    return;
                }
                recording = true;
                readLoop(recorder);
            } catch (RuntimeException e) {
                Log.w(TAG, "Watch microphone capture stopped", e);
            } finally {
                try {
                    if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop();
                    }
                } catch (RuntimeException ignored) {
                }
                recorder.release();
            }
        }

        private void readLoop(AudioRecord recorder) {
            short[] buffer = new short[BLOCK_SIZE];
            BassFilter filter = new BassFilter(recorder.getSampleRate());
            int offset = 0;

            while (active) {
                int read = recorder.read(buffer, offset, BLOCK_SIZE - offset, AudioRecord.READ_NON_BLOCKING);
                if (read < 0) break;
                offset += read;
                if (offset < BLOCK_SIZE) {
                    SystemClock.sleep(5);
                    continue;
                }
                offset = 0;

                filter.analyze(buffer);
                synchronized (MicrophoneBeatTracker.this) {
                    if (active) pulses.analyzeLevels(filter.audible, filter.level, SystemClock.uptimeMillis());
                }
            }
        }
    }
}
