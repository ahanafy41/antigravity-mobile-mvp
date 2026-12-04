package com.ahmed.agyhub.mobile.bridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.MainActivity;
import com.ahmed.agyhub.mobile.core.BridgePolicy;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class NotifyIntentTools {
    private static final String ALERT_CHANNEL_ID = "agy_agent_alerts";
    private final Context ctx;
    private final AtomicInteger notifSeq = new AtomicInteger(5000);

    public NotifyIntentTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        ensureAlertChannel();
    }

    public JSONObject sendLocalNotification(String title, String message) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_NOTIFY))
            return BridgeJson.err("إرسال الإشعارات معطّل من إعدادات جسر أندرويد.");
        if (message == null || message.trim().isEmpty())
            return BridgeJson.err("يجب تمرير نص الإشعار في الحقل message.");
        ensureAlertChannel();
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, notifSeq.get(), openIntent, piFlags);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, ALERT_CHANNEL_ID) : new Notification.Builder(ctx);
        Notification notif = builder
                .setContentTitle(title == null || title.isEmpty() ? "Antigravity" : title)
                .setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message))
                .setSmallIcon(android.R.drawable.ic_dialog_info).setAutoCancel(true).setContentIntent(pi).build();
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        int id = notifSeq.incrementAndGet();
        if (nm != null) nm.notify(id, notif);
        return BridgeJson.ok().put("notification_id", id);
    }

    public JSONObject openSafeIntent(String target) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_INTENTS))
            return BridgeJson.err("فتح الروابط والملفات عبر Intents معطّل من إعدادات جسر أندرويد.");
        if (!BridgePolicy.isAllowedOpenTarget(target))
            return BridgeJson.err("غير مسموح إلا بروابط http/https أو ملفات داخل /sdcard أو /storage أو /ext_sd بدون مسارات ..");
        String t = target.trim();
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (BridgePolicy.isAllowedHttpUrl(t)) {
            intent.setData(Uri.parse(t));
        } else {
            String resolved = resolveExtSdAlias(t);
            File f = new File(resolved);
            if (!f.exists() || !f.isFile()) return BridgeJson.err("الملف غير موجود: " + resolved);
            intent.setDataAndType(LocalFileProvider.fileToContentUri(f), LocalFileProvider.guessMimeType(f.getName()));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        try { ctx.startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException e) { return BridgeJson.err("تعذر فتح الرابط أو الملف: " + e.getMessage()); }
        return BridgeJson.ok().put("opened", t);
    }

    private String resolveExtSdAlias(String path) {
        if (path.startsWith("/ext_sd/")) {
            List<File> rem = LinuxEnv.getRemovableStorageDirs(ctx);
            if (!rem.isEmpty()) return rem.get(0).getAbsolutePath() + path.substring("/ext_sd".length());
        }
        return path;
    }

    private void ensureAlertChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(ALERT_CHANNEL_ID, "تنبيهات الوكيل الذكي", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("إشعارات محلية يرسلها الوكيل الذكي عند انتهاء المهام.");
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }
}
