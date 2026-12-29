package app.beeper.receiver;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** One reusable, short PCM buffer. All commands are serialized on the main looper. */
final class PulsePlayer implements AutoCloseable {
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final AudioTrack speaker;
    private final Runnable onBeat;
    private final Runnable tick = this::play;
    private int interval;
    private long lastBeat;
    private long validUntil;

    PulsePlayer(Runnable onBeat) {
        this.onBeat = onBeat;
        short[] samples = Signal.pulse();
        speaker = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(Signal.SAMPLE_RATE).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.length * 2).build();
        if (speaker.write(samples, 0, samples.length) != samples.length) {
            speaker.release();
            throw new IllegalStateException("Unable to prepare tone");
        }
    }

    void update(double feet, long expiresAt) {
        timer.removeCallbacks(tick);
        boolean silent = interval == 0;
        interval = Signal.periodMs(feet);
        validUntil = expiresAt;
        if (interval == 0) {
            if (!silent) speaker.stop();
        } else if (silent) {
            play();
        } else {
            // Moving closer can bring the next pulse forward. A fix must never
            // reset a slow countdown back to the start on each GPS update.
            timer.postAtTime(tick, lastBeat + interval);
        }
    }

    private void play() {
        if (interval == 0 || SystemClock.elapsedRealtime() >= validUntil) {
            interval = 0;
            return;
        }
        speaker.stop();
        speaker.reloadStaticData();
        speaker.play();
        lastBeat = SystemClock.uptimeMillis();
        timer.postAtTime(tick, lastBeat + interval);
        onBeat.run();
    }

    @Override public void close() {
        timer.removeCallbacks(tick);
        interval = 0;
        speaker.release();
    }
}
