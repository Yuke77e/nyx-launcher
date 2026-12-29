package dev.noir.launcher;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.view.Surface;

import java.nio.ByteBuffer;

/** H.264 / H.265 pictures to a surface, each shown as soon as it is ready. */
final class DashDecoder {
    interface Size { void size(int w, int h); }

    private final MediaCodec codec;
    private final Thread out;
    private volatile boolean stop;
    private boolean wantKey;
    int dropped;

    DashDecoder(boolean hevc, byte[] config, Surface to, final Size size) throws Exception {
        String mime = hevc ? "video/hevc" : "video/avc";
        MediaFormat f = MediaFormat.createVideoFormat(mime, 1920, 1080);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2 << 20);
        f.setInteger("low-latency", 1);
        f.setInteger("priority", 0);
        if (config.length > 0) f.setByteBuffer("csd-0", ByteBuffer.wrap(config));
        codec = MediaCodec.createDecoderByType(mime);
        try {
            codec.configure(f, to, null, 0);
            codec.start();
        } catch (RuntimeException e) { codec.release(); throw e; }
        DashLog.d("Décodeur " + codec.getName());
        out = new Thread("dash-out") {
            @Override public void run() {
                MediaCodec.BufferInfo i = new MediaCodec.BufferInfo();
                try {
                    while (!stop) {
                        int k = codec.dequeueOutputBuffer(i, 20_000);
                        if (k >= 0) {
                            // several ready after a hiccup: only the newest is worth showing
                            int n;
                            while ((n = codec.dequeueOutputBuffer(i, 0)) >= 0) { codec.releaseOutputBuffer(k, false); k = n; }
                            codec.releaseOutputBuffer(k, true);
                            k = n;
                        }
                        if (k == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            MediaFormat o = codec.getOutputFormat();
                            int w = o.getInteger("width"), h = o.getInteger("height");
                            if (o.containsKey("crop-right")) {
                                w = o.getInteger("crop-right") - o.getInteger("crop-left") + 1;
                                h = o.getInteger("crop-bottom") - o.getInteger("crop-top") + 1;
                            }
                            DashLog.d("Image " + w + "x" + h);
                            size.size(w, h);
                        }
                    }
                } catch (IllegalStateException e) { if (!stop) DashLog.d("Décodeur " + e); }
            }
        };
        out.start();
    }

    /** false when the decoder has died */
    boolean feed(byte[] d, boolean key, long pts) {
        if (wantKey && !key) return true;
        try {
            int k = codec.dequeueInputBuffer(500_000);
            if (k < 0) { dropped++; wantKey = true; return true; }      // late: start again at the next whole picture
            ByteBuffer b = codec.getInputBuffer(k);
            if (b == null || b.capacity() < d.length) { codec.queueInputBuffer(k, 0, 0, pts, 0); wantKey = true; return true; }
            b.clear();
            b.put(d);
            codec.queueInputBuffer(k, 0, d.length, pts, 0);
            wantKey = false;
            return out.isAlive();
        } catch (IllegalStateException e) { return false; }
    }

    void close() {
        stop = true;
        try { out.join(500); } catch (InterruptedException ignored) { }
        try { codec.stop(); } catch (IllegalStateException ignored) { }
        codec.release();
    }
}
