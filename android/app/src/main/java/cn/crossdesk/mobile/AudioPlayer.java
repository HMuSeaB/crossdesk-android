package cn.crossdesk.mobile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import java.util.concurrent.ArrayBlockingQueue;

/** Bounded low-latency audio queue: network callbacks never block on the speaker. */
final class AudioPlayer implements AutoCloseable {
    private final ArrayBlockingQueue<byte[]> queue = new ArrayBlockingQueue<>(6);
    private final Context appContext;
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) {
                setEnabled(false);
            }
        }
    };
    private boolean receiverRegistered;
    private volatile boolean closed;
    private volatile boolean enabled = true;
    private final Thread thread = new Thread(this::play, "CrossDesk audio");

    AudioPlayer(Context context) {
        appContext = context == null ? null : context.getApplicationContext();
        if (appContext != null) {
            IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    appContext.registerReceiver(noisyReceiver, filter);
                }
                receiverRegistered = true;
            } catch (Exception ignored) { }
        }
        thread.start();
    }

    void offer(byte[] pcm) {
        if (!closed && enabled && !queue.offer(pcm)) { queue.poll(); queue.offer(pcm); }
    }

    void setEnabled(boolean value) { enabled = value; queue.clear(); }

    private AudioTrack createTrack() {
        int minimum = AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(48000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(minimum, 3840))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build();
        track.play();
        return track;
    }

    private void play() {
        AudioTrack track = null;
        try {
            track = createTrack();
            while (!closed) {
                byte[] data = queue.take();
                if (!enabled) continue;
                int offset = 0;
                while (!closed && enabled && offset < data.length) {
                    if (track == null) {
                        try {
                            track = createTrack();
                        } catch (IllegalArgumentException | IllegalStateException error) {
                            Thread.sleep(150);
                            break;
                        }
                    }
                    int written = track.write(data, offset, data.length - offset, AudioTrack.WRITE_BLOCKING);
                    if (written <= 0) {
                        // Audio route changes (e.g. Bluetooth disconnect) invalidate the track with ERROR_DEAD_OBJECT.
                        track.release();
                        track = null;
                        Thread.sleep(150);
                        break;
                    }
                    offset += written;
                }
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (IllegalArgumentException | IllegalStateException ignored) {
            // Devices with unavailable output can still operate as a silent controller.
        } finally {
            if (track != null) { track.release(); }
        }
    }

    @Override public void close() {
        closed = true;
        queue.clear();
        thread.interrupt();
        if (receiverRegistered && appContext != null) {
            receiverRegistered = false;
            try { appContext.unregisterReceiver(noisyReceiver); } catch (Exception ignored) { }
        }
    }
}
