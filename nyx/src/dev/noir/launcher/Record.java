package dev.noir.launcher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Films the screen while the test bench plays everything, then stops by itself.
 * The video goes to Movies/Noir on the internal storage. Android asks for consent before each recording.
 * Newer calls go through reflection because the app is compiled against API 23.
 */
public final class Record extends Service {
    static final int IDLE = 0, STARTING = 1, ON = 2;
    /** a safety net only: the full test lasts about three minutes */
    static final long MAX_MS = 6 * 60_000L;
    private static final int TYPE_MEDIA_PROJECTION = 0x20;

    static volatile int state = IDLE;
    /** last video, and what went wrong if anything */
    static Uri video;
    static String name = "", error = "";
    static long bytes;

    private static Record running;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private MediaRecorder recorder;
    private VirtualDisplay display;
    private ParcelFileDescriptor file;
    private Uri uri;
    private boolean started;
    private long startedAt, endedAt;

    static boolean supported() { return Build.VERSION.SDK_INT >= 29; }

    /** The system's consent screen; asks for the whole screen directly where Android allows it. */
    static Intent consent(Context c) {
        MediaProjectionManager m = (MediaProjectionManager) c.getSystemService(MEDIA_PROJECTION_SERVICE);
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                Class<?> k = Class.forName("android.media.projection.MediaProjectionConfig");
                Object whole = k.getMethod("createConfigForDefaultDisplay").invoke(null);
                return (Intent) MediaProjectionManager.class.getMethod("createScreenCaptureIntent", k).invoke(m, whole);
            } catch (Exception ignored) {}
        }
        return m.createScreenCaptureIntent();
    }

    /** @param data what the consent screen answered */
    static void begin(Context c, int code, Intent data) {
        if (state != IDLE) return;
        error = "";
        state = STARTING;
        Intent i = new Intent(c, Record.class).putExtra("code", code).putExtra("data", data);
        try { Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i); }
        catch (Exception e) { state = IDLE; error = why(e); }
    }

    static void end() { if (running != null) running.finish(); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (running != null) return START_NOT_STICKY;
        running = this;
        try {
            foreground();
            MediaProjectionManager m = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = m.getMediaProjection(i.getIntExtra("code", 0), (Intent) i.getParcelableExtra("data"));
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { finish(); }
            }, ui);
        } catch (Exception e) { fail(e); return START_NOT_STICKY; }
        ui.postDelayed(new Runnable() { @Override public void run() { film(); } }, 700);      // the consent screen has time to leave
        return START_NOT_STICKY;
    }

    private void foreground() throws Exception {
        Class<?> k = Class.forName("android.app.NotificationChannel");
        Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance("record", "Enregistrement de l'écran", 2);
        NotificationManager.class.getMethod("createNotificationChannel", k).invoke(getSystemService(NOTIFICATION_SERVICE), ch);
        Notification.Builder b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(this, "record");
        Notification n = b.setSmallIcon(android.R.drawable.presence_video_online).setContentTitle("Nyx filme le banc d'essai").build();
        Service.class.getMethod("startForeground", int.class, Notification.class, int.class).invoke(this, 7, n, TYPE_MEDIA_PROJECTION);
    }

    private void film() {
        if (state != STARTING || projection == null) return;
        try {
            DisplayMetrics d = new DisplayMetrics();
            ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(d);
            int w = d.widthPixels & ~1, h = d.heightPixels & ~1;
            name = "noir-essai-" + new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(new Date()) + ".mp4";
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
            v.put("relative_path", "Movies/Noir");
            v.put("is_pending", 1);
            uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
            file = getContentResolver().openFileDescriptor(uri, "rw");
            recorder = new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(w, h);
            recorder.setVideoFrameRate(60);
            recorder.setVideoEncodingBitRate(6_000_000);
            recorder.setOutputFile(file.getFileDescriptor());
            recorder.setOnErrorListener(new MediaRecorder.OnErrorListener() {
                @Override public void onError(MediaRecorder r, int what, int extra) { error = "encodeur " + what + "/" + extra; finish(); }
            });
            recorder.prepare();
            display = projection.createVirtualDisplay("noir", w, h, d.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, null);
            recorder.start();
            started = true;
        } catch (Exception e) { fail(e); return; }
        state = ON;
        startedAt = SystemClock.uptimeMillis();
        Bench.start();
        Bench.startDemo();
        ui.postDelayed(watch, 500);
    }

    /** Ends the video a moment after the test, finished or interrupted. */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (state != ON) return;
            long now = SystemClock.uptimeMillis();
            if (Bench.demo >= 0) endedAt = 0; else if (endedAt == 0) endedAt = now;
            if (endedAt != 0 && now - endedAt > 1500 || now - startedAt > MAX_MS) finish(); else ui.postDelayed(this, 250);
        }
    };

    private void fail(Exception e) { error = why(e); finish(); }

    private static String why(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " : " + e.getMessage());
    }

    private void finish() {
        if (running != this) return;
        running = null;
        ui.removeCallbacksAndMessages(null);
        boolean good = started;
        if (recorder != null) {
            try { if (started) recorder.stop(); } catch (RuntimeException e) { good = false; if (error.isEmpty()) error = "aucune image reçue"; }
            recorder.release();
        }
        if (display != null) display.release();
        if (projection != null) projection.stop();
        if (file != null) {
            long size = file.getStatSize();
            try { file.close(); } catch (Exception ignored) {}
            if (good) bytes = size;
        }
        if (uri != null) {
            try {
                if (good) {
                    ContentValues v = new ContentValues();
                    v.put("is_pending", 0);
                    getContentResolver().update(uri, v, null, null);
                    video = uri;
                } else getContentResolver().delete(uri, null, null);      // the empty file this recording has just created
            } catch (Exception e) { if (error.isEmpty()) error = why(e); }
        }
        state = IDLE;
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() { finish(); super.onDestroy(); }
}
