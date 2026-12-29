package dev.noir.launcher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/** Keeps Nyx awake behind CarPlay while the dashcam is watched. */
public class DashService extends Service {
    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        try {
            Notification.Builder b = new Notification.Builder(this).setSmallIcon(android.R.drawable.presence_video_online).setContentTitle("Dashcam");
            if (Build.VERSION.SDK_INT >= 26) {
                Class<?> k = Class.forName("android.app.NotificationChannel");
                Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance("dash", "Dashcam", 1);
                NotificationManager.class.getMethod("createNotificationChannel", k).invoke(getSystemService(Context.NOTIFICATION_SERVICE), ch);
                Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, "dash");
            }
            startForeground(77, b.build());
        } catch (Exception e) { DashLog.d("Service " + e); }
        return START_NOT_STICKY;
    }
}
