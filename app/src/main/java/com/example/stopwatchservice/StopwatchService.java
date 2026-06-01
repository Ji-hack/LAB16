package com.example.stopwatchservice;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.Timer;
import java.util.TimerTask;

/**
 * Background foreground service that tracks elapsed time and
 * broadcasts periodic updates to any registered receiver.
 */
public class StopwatchService extends Service {

    public static final String ACTION_STOP    = "ACTION_STOP";
    public static final String ACTION_PAUSE   = "ACTION_PAUSE";
    public static final String ACTION_RESUME  = "ACTION_RESUME";
    public static final String BROADCAST_TICK = "CHRONO_TICK";
    public static final String EXTRA_ELAPSED  = "ELAPSED_MS";

    private static final int    NOTIFICATION_ID = 2024;
    private static final String CHANNEL_ID      = "pulse_channel";

    private final IBinder binder = new TimerBinder();

    private Timer   tickTimer;
    private long    sessionStartMs  = 0;
    private long    totalAccumMs    = 0;
    private boolean isTicking       = false;

    private NotificationManager notificationMgr;

    /** Exposes this service instance to bound components */
    public class TimerBinder extends Binder {
        public StopwatchService getService() {
            return StopwatchService.this;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        notificationMgr = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_STICKY;

        String action = intent.getAction();

        if (ACTION_STOP.equals(action)) {
            shutdownService();
            return START_NOT_STICKY;
        }
        if (ACTION_PAUSE.equals(action)) {
            pauseTimer();
            return START_STICKY;
        }
        if (ACTION_RESUME.equals(action)) {
            resumeTimer();
            return START_STICKY;
        }

        // Initial start
        if (!isTicking) {
            totalAccumMs   = 0;
            sessionStartMs = System.currentTimeMillis();
            isTicking      = true;
            startForeground(NOTIFICATION_ID, buildNotification(0));
            beginTicking();
        }
        return START_STICKY;
    }

    /** Schedules a recurring task that fires every 100ms */
    private void beginTicking() {
        tickTimer = new Timer("TickThread", true);
        tickTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                long elapsed = computeElapsed();
                updateNotification(elapsed);
                broadcastElapsed(elapsed);
            }
        }, 0L, 100L);
    }

    private void pauseTimer() {
        if (isTicking) {
            totalAccumMs += System.currentTimeMillis() - sessionStartMs;
            isTicking = false;
            if (tickTimer != null) {
                tickTimer.cancel();
                tickTimer = null;
            }
        }
    }

    private void resumeTimer() {
        if (!isTicking) {
            sessionStartMs = System.currentTimeMillis();
            isTicking      = true;
            beginTicking();
        }
    }

    private void shutdownService() {
        if (tickTimer != null) {
            tickTimer.cancel();
            tickTimer = null;
        }
        isTicking    = false;
        totalAccumMs = 0;
        stopForeground(true);
        stopSelf();
    }

    private long computeElapsed() {
        if (!isTicking) return totalAccumMs;
        return totalAccumMs + (System.currentTimeMillis() - sessionStartMs);
    }

    private void broadcastElapsed(long elapsedMs) {
        Intent intent = new Intent(BROADCAST_TICK);
        intent.putExtra(EXTRA_ELAPSED, elapsedMs);
        sendBroadcast(intent);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Stopwatch", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Stopwatch running in background");
            notificationMgr.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(long elapsedMs) {
        Intent stopIntent = new Intent(this, StopwatchService.class);
        stopIntent.setAction(ACTION_STOP);
        int piFlags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent stopPendingIntent =
                PendingIntent.getService(this, 0, stopIntent, piFlags);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("⏱ Stopwatch — running")
                .setContentText(formatMillis(elapsedMs))
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(android.R.drawable.ic_media_pause, "Stop", stopPendingIntent)
                .build();
    }

    private void updateNotification(long elapsedMs) {
        notificationMgr.notify(NOTIFICATION_ID, buildNotification(elapsedMs));
    }

    /** Converts milliseconds to a human-readable time string */
    public static String formatMillis(long ms) {
        long centiseconds = (ms % 1000) / 10;
        long seconds      = (ms / 1000) % 60;
        long minutes      = (ms / 60_000) % 60;
        long hours        = ms / 3_600_000;

        if (hours > 0) {
            return String.format("%02d:%02d:%02d.%02d", hours, minutes, seconds, centiseconds);
        }
        return String.format("%02d:%02d.%02d", minutes, seconds, centiseconds);
    }

    public long getElapsedMs() {
        return computeElapsed();
    }

    public boolean isRunning() {
        return isTicking;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        if (tickTimer != null) tickTimer.cancel();
        stopForeground(true);
        super.onDestroy();
    }
}
