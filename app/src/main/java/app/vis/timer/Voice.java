package app.vis.timer;

import android.content.Context;
import android.content.res.AssetManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

final class Voice {
    private static final int RATE = 24000;
    private final AssetManager assets;
    private final HandlerThread worker = new HandlerThread("JustFiveMore speech");
    private final Handler handler;
    private AudioTrack track;

    Voice(Context context) {
        assets = context.getAssets();
        worker.start();
        handler = new Handler(worker.getLooper());
    }

    void say(List<String> clips) {
        handler.removeCallbacksAndMessages(null);
        handler.post(() -> {
            release();
            try {
                byte[] audio = join(clips);
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(audio.length).build();
                if (track.write(audio, 0, audio.length) != audio.length) {
                    throw new IOException("Incomplete audio buffer");
                }
                track.play();
                handler.postDelayed(this::release, 300 + 500L * audio.length / RATE);
            } catch (IOException | RuntimeException error) {
                Log.e("JustFiveMore", "Could not play " + clips, error);
                release();
            }
        });
    }

    private byte[] join(List<String> clips) throws IOException {
        ByteArrayOutputStream audio = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (String clip : clips) {
            if (clip.equals("pause")) {
                audio.write(new byte[RATE / 3]);
                continue;
            }
            try (InputStream input = assets.open("voice/" + clip + ".pcm")) {
                int length;
                while ((length = input.read(buffer)) != -1) audio.write(buffer, 0, length);
            }
        }
        return audio.toByteArray();
    }

    private void release() {
        if (track == null) return;
        track.release();
        track = null;
    }

    void stop() {
        handler.removeCallbacksAndMessages(null);
        handler.post(this::release);
    }

    void close() {
        stop();
        worker.quitSafely();
    }
}
