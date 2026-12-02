package com.ahmed.agyhub.mobile.bridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.MainActivity;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Core Android Bridge tools (battery, network, clipboard, notifications, safe ACTION_VIEW intent).
 */
public final class AndroidCoreTools {

    private static final String ALERT_CHANNEL_ID = "agy_agent_alerts";

    private final Context ctx;
    private final AtomicInteger notifSeq = new AtomicInteger(5000);

    public AndroidCoreTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        ensureAlertChannel();
    }

    public JSONObject getBatteryStatus() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_BATTERY)) {
            return BridgeJson.err("قراءة حالة البطارية معطّلة من إعدادات جسر أندرويد.");
        }
        Intent battery = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        JSONObject out = BridgeJson.ok();
        if (battery != null) {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int pct = scale > 0 ? Math.round((level * 100f) / scale) : level;
            int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            int tempTenths = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);

            String statusStr = "unknown";
            if (status == BatteryManager.BATTERY_STATUS_CHARGING) statusStr = "charging";
            else if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) statusStr = "discharging";
            else if (status == BatteryManager.BATTERY_STATUS_FULL) statusStr = "full";
            else if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING) statusStr = "not_charging";

            String plugStr = "unplugged";
            if (plugged == BatteryManager.BATTERY_PLUGGED_AC) plugStr = "ac";
            else if (plugged == BatteryManager.BATTERY_PLUGGED_USB) plugStr = "usb";
            else if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) plugStr = "wireless";

            out.put("percentage", pct);
            out.put("status", statusStr);
            out.put("plugged", plugStr);
            out.put("temperature_c", tempTenths / 10.0);
        }
        out.put("wakelock_active", HubService.wakeLockActive);
        return out;
    }

    public JSONObject getNetworkStatus() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_NETWORK)) {
            return BridgeJson.err("قراءة حالة الشبكة معطّلة من إعدادات جسر أندرويد.");
        }
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return BridgeJson.err("ConnectivityManager unavailable");
        }
        Network active = cm.getActiveNetwork();
        NetworkCapabilities caps = active != null ? cm.getNetworkCapabilities(active) : null;
        if (caps == null) {
            return BridgeJson.ok().put("connected", false).put("type", "none");
        }
        boolean hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        boolean validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        boolean wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        boolean cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
        boolean vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        boolean metered = cm.isActiveNetworkMetered();

        String type = wifi ? "wifi" : (cellular ? "cellular" : "other");
        return BridgeJson.ok()
                .put("connected", hasInternet)
                .put("validated", validated)
                .put("type", type)
                .put("vpn", vpn)
                .put("metered", metered);
    }

    public JSONObject readClipboard() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_CLIPBOARD)) {
            return BridgeJson.err("قراءة/كتابة الحافظة معطّلة من إعدادات جسر أندرويد.");
        }
        AtomicReference<String> clipText = new AtomicReference<>(null);
        AtomicReference<String> errRef = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);

        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                        && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(ctx);
                    clipText.set(cs != null ? cs.toString() : "");
                }
            } catch (Exception e) {
                errRef.set(e.getMessage());
            } finally {
                latch.countDown();
            }
        });

        try {
            latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        if (errRef.get() != null) {
            return BridgeJson.err("تعذر قراءة الحافظة: " + errRef.get());
        }
        JSONObject out = BridgeJson.ok();
        if (clipText.get() == null) {
            out.put("text", "");
            out.put("note", "الحافظة فارغة أو محجوبة لأن التطبيق في الخلفية (قيد أندرويد 10+). افتح التطبيق في الواجهة لقراءتها.");
        } else {
            out.put("text", clipText.get());
        }
        return out;
    }

    public JSONObject writeClipboard(String text) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_CLIPBOARD)) {
            return BridgeJson.err("قراءة/كتابة الحافظة معطّلة من إعدادات جسر أندرويد.");
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> errRef = new AtomicReference<>(null);

        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("NexusShell", text));
                }
            } catch (Exception e) {
                errRef.set(e.getMessage());
            } finally {
                latch.countDown();
            }
        });

        try {
            latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        if (errRef.get() != null) {
            return BridgeJson.err("تعذر الكتابة في الحافظة: " + errRef.get());
        }
        return BridgeJson.ok().put("length", text.length());
    }

    public JSONObject sendLocalNotification(String title, String message) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_NOTIFY)) {
            return BridgeJson.err("إرسال الإشعارات معطّل من إعدادات جسر أندرويد.");
        }
        if (message == null || message.trim().isEmpty()) {
            return BridgeJson.err("يجب تمرير نص الإشعار في الحقل message.");
        }
        ensureAlertChannel();
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, notifSeq.get(), openIntent, piFlags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, ALERT_CHANNEL_ID)
                : new Notification.Builder(ctx);
        Notification notif = builder
                .setContentTitle(title == null || title.isEmpty() ? "Nexus Shell" : title)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        int id = notifSeq.incrementAndGet();
        if (nm != null) {
            nm.notify(id, notif);
        }
        return BridgeJson.ok().put("notification_id", id);
    }

    public JSONObject openSafeIntent(String target) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_INTENTS)) {
            return BridgeJson.err("فتح الروابط والملفات عبر Intents معطّل من إعدادات جسر أندرويد.");
        }
        if (!BridgePolicy.isAllowedOpenTarget(target)) {
            return BridgeJson.err("غير مسموح إلا بروابط http/https أو ملفات داخل /sdcard أو /storage أو /ext_sd بدون مسارات ..");
        }
        String t = target.trim();
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        if (BridgePolicy.isAllowedHttpUrl(t)) {
            intent.setData(Uri.parse(t));
        } else {
            String resolved = resolveExtSdAlias(t);
            File f = new File(resolved);
            if (!f.exists() || !f.isFile()) {
                return BridgeJson.err("الملف غير موجود: " + resolved);
            }
            Uri contentUri = LocalFileProvider.fileToContentUri(f);
            String mime = LocalFileProvider.guessMimeType(f.getName());
            intent.setDataAndType(contentUri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }

        try {
            ctx.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            return BridgeJson.err("تعذر فتح الرابط أو الملف: " + e.getMessage());
        }
        return BridgeJson.ok().put("opened", t);
    }

    private String resolveExtSdAlias(String path) {
        if (path.startsWith("/ext_sd/")) {
            List<File> rem = LinuxEnv.getRemovableStorageDirs(ctx);
            if (!rem.isEmpty()) {
                return rem.get(0).getAbsolutePath() + path.substring("/ext_sd".length());
            }
        }
        return path;
    }

    public void appendSchemas(JSONArray tools) throws JSONException {
        tools.put(BridgeJson.makeToolSchema(
                "android_battery_status",
                "Read Android device battery percentage, charging state, charger type, temperature, and WakeLock state.",
                new JSONObject(), new JSONArray()
        ));
        tools.put(BridgeJson.makeToolSchema(
                "android_network_status",
                "Read Android network connectivity status (connected, Wi-Fi/cellular, VPN, metered).",
                new JSONObject(), new JSONArray()
        ));
        tools.put(BridgeJson.makeToolSchema(
                "android_clipboard_read",
                "Read the current Android clipboard text (requires app in foreground on Android 10+).",
                new JSONObject(), new JSONArray()
        ));

        JSONObject clipWriteProps = new JSONObject();
        clipWriteProps.put("text", new JSONObject().put("type", "string").put("description", "Text to copy to Android clipboard"));
        tools.put(BridgeJson.makeToolSchema(
                "android_clipboard_write",
                "Write text to the Android system clipboard.",
                clipWriteProps, new JSONArray().put("text")
        ));

        JSONObject notifyProps = new JSONObject();
        notifyProps.put("title", new JSONObject().put("type", "string").put("description", "Notification title"));
        notifyProps.put("message", new JSONObject().put("type", "string").put("description", "Notification message body"));
        tools.put(BridgeJson.makeToolSchema(
                "android_notify",
                "Send a local Android notification to alert the user when a long task completes.",
                notifyProps, new JSONArray().put("message")
        ));

        JSONObject openProps = new JSONObject();
        openProps.put("target", new JSONObject().put("type", "string")
                .put("description", "https:// URL or /sdcard/... or /storage/... or /ext_sd/... file path"));
        tools.put(BridgeJson.makeToolSchema(
                "android_open_intent",
                "Open an http/https URL or local storage file via safe content:// ACTION_VIEW Intent.",
                openProps, new JSONArray().put("target")
        ));
    }

    private void ensureAlertChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "تنبيهات الوكيل الذكي",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            ch.setDescription("إشعارات محلية يرسلها الوكيل الذكي عند انتهاء المهام.");
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(ch);
            }
        }
    }
}
