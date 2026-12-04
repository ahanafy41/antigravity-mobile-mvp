package com.ahmed.agyhub.mobile.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.MainActivity;

public final class HubNotificationHelper {

    public static final String CHANNEL_ID = "agy_hub_channel";
    public static final int NOTIF_ID = 4410;

    private HubNotificationHelper() {
    }

    public static void createChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "خادم أنتي جرافيتي", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("إشعار تشغيل خادم أنتي جرافيتي وجسر أندرويد في الخلفية");
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    public static String buildStatusSummary() {
        String mode = HubService.runningInDebian ? "Debian لينكس" : "الوضع الأساسي";
        String wl = HubService.wakeLockActive ? " | WakeLock مفعّل" : " | WakeLock متوقف";
        if (HubService.activePort > 0) {
            return mode + " (منفذ " + HubService.activePort + ")" + wl;
        }
        return "جاري تشغيل خادم أنتي جرافيتي" + wl;
    }

    public static void updateNotification(Context ctx, String text) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification(ctx, text));
    }

    public static Notification buildNotification(Context ctx, String text) {
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;

        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(ctx, 0, openIntent, piFlags);

        Intent wlIntent = new Intent(ctx, HubService.class);
        wlIntent.setAction(HubService.ACTION_TOGGLE_WAKELOCK);
        PendingIntent wlPi = PendingIntent.getService(ctx, 2, wlIntent, piFlags);

        Intent stopIntent = new Intent(ctx, HubService.class);
        stopIntent.setAction(HubService.ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(ctx, 1, stopIntent, piFlags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, CHANNEL_ID) : new Notification.Builder(ctx);
        String wlLabel = HubService.wakeLockActive ? "إيقاف WakeLock" : "تشغيل WakeLock";
        return builder.setContentTitle("أنتي جرافيتي").setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(openPi).setOngoing(true)
                .addAction(new Notification.Action.Builder(0, wlLabel, wlPi).build())
                .addAction(new Notification.Action.Builder(0, "إيقاف", stopPi).build())
                .build();
    }
}
