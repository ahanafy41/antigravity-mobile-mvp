package com.ahmed.agyhub.mobile;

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
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Loopback-only authenticated Android Bridge exposing both:
 *  - Official MCP JSON-RPC 2.0 over HTTP (POST /mcp)
 *  - Simple REST endpoints (/api/*) for the agy-android CLI inside Debian.
 */
public final class AndroidBridgeServer {

    public static final String PREFS_NAME = "agy_bridge_prefs";
    public static final String PREF_BATTERY = "allow_battery";
    public static final String PREF_NETWORK = "allow_network";
    public static final String PREF_CLIPBOARD = "allow_clipboard";
    public static final String PREF_NOTIFY = "allow_notify";
    public static final String PREF_INTENTS = "allow_intents";
    public static final String PREF_HARDWARE = "allow_hardware";

    private static final String ALERT_CHANNEL_ID = "agy_agent_alerts";
    private static final int PORT_START = 4435;
    private static final int PORT_END = 4450;

    private final Context ctx;
    private final String authToken;
    private final AndroidHardwareTools hardwareTools;
    private final AndroidPhase2Tools phase2Tools;
    private final AtomicInteger notifSeq = new AtomicInteger(5000);
    private volatile boolean running = false;
    private volatile int port = -1;
    private ServerSocket serverSocket;
    private ExecutorService pool;

    public AndroidBridgeServer(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.authToken = generateToken();
        this.hardwareTools = new AndroidHardwareTools(this.ctx);
        this.phase2Tools = new AndroidPhase2Tools(this.ctx);
        ensureAlertChannel();
    }

    public static boolean isCapabilityEnabled(Context ctx, String key) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(key, true);
    }

    public static void setCapabilityEnabled(Context ctx, String key, boolean enabled) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        sp.edit().putBoolean(key, enabled).apply();
    }

    public int getPort() {
        return port;
    }

    public String getAuthToken() {
        return authToken;
    }

    public String getMcpUrl() {
        return "http://127.0.0.1:" + port + "/mcp";
    }

    public boolean start() {
        if (running) return true;
        InetAddress loopback;
        try {
            loopback = InetAddress.getByName("127.0.0.1");
        } catch (IOException e) {
            return false;
        }
        for (int p = PORT_START; p <= PORT_END; p++) {
            try {
                serverSocket = new ServerSocket(p, 16, loopback);
                port = p;
                break;
            } catch (IOException ignored) {
            }
        }
        if (serverSocket == null) {
            return false;
        }
        running = true;
        pool = Executors.newCachedThreadPool();
        Thread acceptThread = new Thread(() -> {
            while (running) {
                try {
                    Socket sock = serverSocket.accept();
                    pool.execute(() -> handleClient(sock));
                } catch (IOException e) {
                    if (!running) break;
                }
            }
        }, "agy-bridge-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        return true;
    }

    public void stop() {
        running = false;
        hardwareTools.shutdown();
        phase2Tools.shutdown();
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
        port = -1;
    }

    private void handleClient(Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(35000);
            BufferedInputStream in = new BufferedInputStream(s.getInputStream(), 16384);
            OutputStream out = s.getOutputStream();

            String requestLine = readAsciiLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                sendJson(out, 400, "{\"ok\":false,\"error\":\"bad request\"}");
                return;
            }
            String method = parts[0].toUpperCase(Locale.US);
            String path = parts[1];
            int qIdx = path.indexOf('?');
            if (qIdx >= 0) path = path.substring(0, qIdx);

            Map<String, String> headers = new HashMap<>();
            String hLine;
            while ((hLine = readAsciiLine(in)) != null && !hLine.isEmpty()) {
                int colon = hLine.indexOf(':');
                if (colon > 0) {
                    headers.put(
                            hLine.substring(0, colon).trim().toLowerCase(Locale.US),
                            hLine.substring(colon + 1).trim()
                    );
                }
            }

            int contentLen = 0;
            String cl = headers.get("content-length");
            if (cl != null) {
                try {
                    contentLen = Integer.parseInt(cl);
                } catch (NumberFormatException ignored) {
                }
            }
            byte[] bodyBytes = new byte[0];
            if (contentLen > 0 && contentLen <= 2 * 1024 * 1024) {
                bodyBytes = readFixed(in, contentLen);
            }
            String bodyStr = new String(bodyBytes, StandardCharsets.UTF_8);

            if ("GET".equals(method) && "/health".equals(path)) {
                sendJson(out, 200, "{\"ok\":true,\"status\":\"ok\",\"port\":" + port + "}");
                return;
            }

            String authHeader = headers.get("authorization");
            String expected = "Bearer " + authToken;
            if (!constantTimeEquals(authHeader, expected)) {
                sendJson(out, 401, "{\"ok\":false,\"error\":\"unauthorized\"}");
                return;
            }

            if ("/mcp".equals(path)) {
                if ("GET".equals(method)) {
                    sendJson(out, 405, "{\"ok\":false,\"error\":\"use POST for JSON-RPC\"}");
                    return;
                }
                handleMcpRpc(out, bodyStr);
                return;
            }

            if (path.startsWith("/api/")) {
                handleRestApi(out, method, path, bodyStr);
                return;
            }

            sendJson(out, 404, "{\"ok\":false,\"error\":\"not found\"}");
        } catch (Exception ignored) {
        }
    }

    private void handleMcpRpc(OutputStream out, String bodyStr) throws IOException {
        try {
            JSONObject req = new JSONObject(bodyStr);
            Object id = req.has("id") ? req.get("id") : null;
            String method = req.optString("method", "");

            if ("notifications/initialized".equals(method) || "notifications/cancelled".equals(method)) {
                sendRaw(out, 202, "Accepted", "application/json", new byte[0]);
                return;
            }

            JSONObject resp = new JSONObject();
            resp.put("jsonrpc", "2.0");
            if (id != null) {
                resp.put("id", id);
            }

            if ("initialize".equals(method)) {
                JSONObject result = new JSONObject();
                result.put("protocolVersion", "2024-11-05");
                JSONObject caps = new JSONObject();
                caps.put("tools", new JSONObject());
                result.put("capabilities", caps);
                JSONObject info = new JSONObject();
                info.put("name", "android-bridge");
                info.put("version", "0.5.0");
                result.put("serverInfo", info);
                resp.put("result", result);
                sendJson(out, 200, resp.toString());
                return;
            }

            if ("ping".equals(method)) {
                resp.put("result", new JSONObject());
                sendJson(out, 200, resp.toString());
                return;
            }

            if ("tools/list".equals(method)) {
                JSONObject result = new JSONObject();
                result.put("tools", buildToolSchemas());
                resp.put("result", result);
                sendJson(out, 200, resp.toString());
                return;
            }

            if ("tools/call".equals(method)) {
                JSONObject params = req.optJSONObject("params");
                String toolName = params != null ? params.optString("name", "") : "";
                JSONObject args = params != null ? params.optJSONObject("arguments") : null;
                if (args == null) args = new JSONObject();

                JSONObject callOut = invokeTool(toolName, args);
                boolean isErr = callOut.optBoolean("_isError", false);
                callOut.remove("_isError");

                JSONArray content = new JSONArray();
                JSONObject textPart = new JSONObject();
                textPart.put("type", "text");
                textPart.put("text", callOut.toString(2));
                content.put(textPart);

                JSONObject result = new JSONObject();
                result.put("content", content);
                result.put("isError", isErr);
                resp.put("result", result);
                sendJson(out, 200, resp.toString());
                return;
            }

            JSONObject err = new JSONObject();
            err.put("code", -32601);
            err.put("message", "Method not found: " + method);
            resp.put("error", err);
            sendJson(out, 200, resp.toString());
        } catch (JSONException e) {
            sendJson(out, 400, "{\"jsonrpc\":\"2.0\",\"error\":{\"code\":-32700,\"message\":\"Invalid JSON\"}}");
        }
    }

    private void handleRestApi(OutputStream out, String method, String path, String bodyStr) throws IOException {
        try {
            JSONObject args = bodyStr.trim().isEmpty() ? new JSONObject() : new JSONObject(bodyStr);
            String toolName;
            switch (path) {
                case "/api/battery":
                    toolName = "android_battery_status";
                    break;
                case "/api/network":
                    toolName = "android_network_status";
                    break;
                case "/api/clipboard":
                    toolName = "POST".equals(method) && args.has("text")
                            ? "android_clipboard_write" : "android_clipboard_read";
                    break;
                case "/api/notify":
                    toolName = "android_notify";
                    break;
                case "/api/open":
                    toolName = "android_open_intent";
                    break;
                case "/api/torch":
                    toolName = "android_torch";
                    break;
                case "/api/vibrate":
                    toolName = "android_vibrate";
                    break;
                case "/api/location":
                    toolName = "android_location";
                    break;
                case "/api/volume":
                    toolName = "android_volume";
                    break;
                case "/api/tts":
                    toolName = "android_tts_speak";
                    break;
                case "/api/wakelock":
                    toolName = "android_wakelock";
                    break;
                case "/api/toast":
                    toolName = "android_toast";
                    break;
                case "/api/sensors":
                    toolName = "android_sensor_list";
                    break;
                case "/api/sensor":
                    toolName = "android_sensor_read";
                    break;
                case "/api/mic":
                    toolName = "android_mic_record";
                    break;
                case "/api/brightness":
                    toolName = "android_brightness";
                    break;
                case "/api/photo":
                    toolName = "android_camera_photo";
                    break;
                default:
                    sendJson(out, 404, "{\"ok\":false,\"error\":\"unknown api endpoint\"}");
                    return;
            }
            JSONObject res = invokeTool(toolName, args);
            boolean isErr = res.optBoolean("_isError", false);
            res.remove("_isError");
            sendJson(out, isErr ? 403 : 200, res.toString());
        } catch (JSONException e) {
            sendJson(out, 400, "{\"ok\":false,\"error\":\"invalid json body\"}");
        }
    }

    public JSONObject invokeTool(String name, JSONObject args) throws JSONException {
        switch (name) {
            case "android_battery_status":
                return getBatteryStatus();
            case "android_network_status":
                return getNetworkStatus();
            case "android_clipboard_read":
                return readClipboard();
            case "android_clipboard_write":
                return writeClipboard(args.optString("text", ""));
            case "android_notify":
                return sendLocalNotification(
                        args.optString("title", "أنتي جرافيتي"),
                        args.optString("message", "")
                );
            case "android_open_intent":
                return openSafeIntent(args.optString("target", ""));
            case "android_torch":
                return hardwareTools.setTorch(args);
            case "android_vibrate":
                return hardwareTools.vibrate(args);
            case "android_location":
                return hardwareTools.getLocation(args);
            case "android_volume":
                return hardwareTools.handleVolume(args);
            case "android_tts_speak":
                return hardwareTools.speakTts(args);
            case "android_wakelock":
                return hardwareTools.handleWakeLock(args);
            case "android_toast":
                return hardwareTools.showToast(args);
            case "android_sensor_list":
                return phase2Tools.listSensors();
            case "android_sensor_read":
                return phase2Tools.readSensor(args);
            case "android_mic_record":
                return phase2Tools.handleMicRecord(args);
            case "android_brightness":
                return phase2Tools.handleBrightness(args);
            case "android_camera_photo":
                return phase2Tools.capturePhoto(args);
            default:
                return errorJson("Unknown tool: " + name);
        }
    }

    private JSONObject getBatteryStatus() throws JSONException {
        if (!isCapabilityEnabled(ctx, PREF_BATTERY)) {
            return errorJson("قراءة حالة البطارية معطّلة من إعدادات جسر أندرويد.");
        }
        Intent battery = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        JSONObject out = new JSONObject().put("ok", true);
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

    private JSONObject getNetworkStatus() throws JSONException {
        if (!isCapabilityEnabled(ctx, PREF_NETWORK)) {
            return errorJson("قراءة حالة الشبكة معطّلة من إعدادات جسر أندرويد.");
        }
        JSONObject out = new JSONObject().put("ok", true);
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return errorJson("ConnectivityManager unavailable");
        }
        Network active = cm.getActiveNetwork();
        NetworkCapabilities caps = active != null ? cm.getNetworkCapabilities(active) : null;
        if (caps == null) {
            out.put("connected", false);
            out.put("type", "none");
            return out;
        }
        boolean hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        boolean validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        boolean wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        boolean cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
        boolean vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        boolean metered = cm.isActiveNetworkMetered();

        String type = wifi ? "wifi" : (cellular ? "cellular" : "other");
        out.put("connected", hasInternet);
        out.put("validated", validated);
        out.put("type", type);
        out.put("vpn", vpn);
        out.put("metered", metered);
        return out;
    }

    private JSONObject readClipboard() throws JSONException {
        if (!isCapabilityEnabled(ctx, PREF_CLIPBOARD)) {
            return errorJson("قراءة/كتابة الحافظة معطّلة من إعدادات جسر أندرويد.");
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
            return errorJson("تعذر قراءة الحافظة: " + errRef.get());
        }
        JSONObject out = new JSONObject().put("ok", true);
        if (clipText.get() == null) {
            out.put("text", "");
            out.put("note", "الحافظة فارغة أو محجوبة لأن التطبيق في الخلفية (قيد أندرويد 10+). افتح التطبيق في الواجهة لقراءتها.");
        } else {
            out.put("text", clipText.get());
        }
        return out;
    }

    private JSONObject writeClipboard(String text) throws JSONException {
        if (!isCapabilityEnabled(ctx, PREF_CLIPBOARD)) {
            return errorJson("قراءة/كتابة الحافظة معطّلة من إعدادات جسر أندرويد.");
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> errRef = new AtomicReference<>(null);

        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Antigravity", text));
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
            return errorJson("تعذر الكتابة في الحافظة: " + errRef.get());
        }
        return new JSONObject().put("ok", true).put("length", text.length());
    }

    private JSONObject sendLocalNotification(String title, String message) throws JSONException {
        if (!isCapabilityEnabled(ctx, PREF_NOTIFY)) {
            return errorJson("إرسال الإشعارات معطّل من إعدادات جسر أندرويد.");
        }
        if (message == null || message.trim().isEmpty()) {
            return errorJson("يجب تمرير نص الإشعار في الحقل message.");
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
                .setContentTitle(title == null || title.isEmpty() ? "أنتي جرافيتي" : title)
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
        return new JSONObject().put("ok", true).put("notification_id", id);
    }

    private JSONObject openSafeIntent(String target) throws JSONException {
        if (!isCapabilityEnabled(ctx, PREF_INTENTS)) {
            return errorJson("فتح الروابط والملفات عبر Intents معطّل من إعدادات جسر أندرويد.");
        }
        if (target == null || target.trim().isEmpty()) {
            return errorJson("يجب تمرير الرابط أو مسار الملف في الحقل target.");
        }
        String t = target.trim();
        Uri uri;
        if (t.startsWith("http://") || t.startsWith("https://")) {
            uri = Uri.parse(t);
        } else if (t.startsWith("/sdcard/") || t.startsWith("/storage/")) {
            File f = new File(t);
            if (!f.exists()) {
                return errorJson("الملف غير موجود: " + t);
            }
            uri = Uri.fromFile(f);
        } else {
            return errorJson("غير مسموح إلا بروابط http/https أو ملفات داخل /sdcard أو /storage.");
        }

        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            return errorJson("تعذر فتح الرابط أو الملف: " + e.getMessage());
        }
        return new JSONObject().put("ok", true).put("opened", t);
    }

    private JSONArray buildToolSchemas() throws JSONException {
        JSONArray tools = new JSONArray();

        // Core 6 tools
        tools.put(makeToolSchema(
                "android_battery_status",
                "Read Android device battery percentage, charging state, charger type, temperature, and WakeLock state.",
                new JSONObject(),
                new JSONArray()
        ));
        tools.put(makeToolSchema(
                "android_network_status",
                "Read Android network connectivity status (connected, Wi-Fi/cellular, VPN, metered).",
                new JSONObject(),
                new JSONArray()
        ));
        tools.put(makeToolSchema(
                "android_clipboard_read",
                "Read the current Android clipboard text (requires app in foreground on Android 10+).",
                new JSONObject(),
                new JSONArray()
        ));

        JSONObject clipWriteProps = new JSONObject();
        clipWriteProps.put("text", new JSONObject().put("type", "string").put("description", "Text to copy to Android clipboard"));
        tools.put(makeToolSchema(
                "android_clipboard_write",
                "Write text to the Android system clipboard.",
                clipWriteProps,
                new JSONArray().put("text")
        ));

        JSONObject notifyProps = new JSONObject();
        notifyProps.put("title", new JSONObject().put("type", "string").put("description", "Notification title"));
        notifyProps.put("message", new JSONObject().put("type", "string").put("description", "Notification message body"));
        tools.put(makeToolSchema(
                "android_notify",
                "Send a local Android notification to alert the user when a long task completes.",
                notifyProps,
                new JSONArray().put("message")
        ));

        JSONObject openProps = new JSONObject();
        openProps.put("target", new JSONObject().put("type", "string").put("description", "https:// URL or /sdcard/... or /storage/... file path"));
        tools.put(makeToolSchema(
                "android_open_intent",
                "Open an http/https URL or /sdcard or /storage file using official Android ACTION_VIEW Intent.",
                openProps,
                new JSONArray().put("target")
        ));

        // Phase 1 expanded Termux:API-grade tools
        JSONObject torchProps = new JSONObject();
        torchProps.put("enabled", new JSONObject().put("type", "boolean").put("description", "true to turn flashlight ON, false to turn OFF"));
        tools.put(makeToolSchema(
                "android_torch",
                "Turn the Android camera flashlight (torch) on or off.",
                torchProps,
                new JSONArray().put("enabled")
        ));

        JSONObject vibProps = new JSONObject();
        vibProps.put("duration_ms", new JSONObject().put("type", "integer").put("description", "Vibration duration in milliseconds (10..10000, default 300)"));
        vibProps.put("pattern", new JSONObject().put("type", "array")
                .put("items", new JSONObject().put("type", "integer"))
                .put("description", "Optional vibration timing pattern in ms, e.g. [0, 200, 100, 200]"));
        tools.put(makeToolSchema(
                "android_vibrate",
                "Vibrate the Android device for a duration or custom timing pattern.",
                vibProps,
                new JSONArray()
        ));

        JSONObject locProps = new JSONObject();
        locProps.put("provider", new JSONObject().put("type", "string").put("description", "Provider: auto (default), gps, or network"));
        locProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (2000..30000, default 10000)"));
        locProps.put("allow_cached", new JSONObject().put("type", "boolean").put("description", "Fall back to last known location if fresh fix times out (default true)"));
        tools.put(makeToolSchema(
                "android_location",
                "Get current GPS/network location (latitude, longitude, accuracy, altitude).",
                locProps,
                new JSONArray()
        ));

        JSONObject volProps = new JSONObject();
        volProps.put("stream", new JSONObject().put("type", "string").put("description", "Stream: all (default for read), media, ring, alarm, or notification"));
        volProps.put("level", new JSONObject().put("type", "integer").put("description", "Optional raw volume level (0..max) to set"));
        volProps.put("percent", new JSONObject().put("type", "integer").put("description", "Optional volume percentage (0..100) to set"));
        tools.put(makeToolSchema(
                "android_volume",
                "Read or set Android audio stream volume (media, ring, alarm, notification).",
                volProps,
                new JSONArray()
        ));

        JSONObject ttsProps = new JSONObject();
        ttsProps.put("text", new JSONObject().put("type", "string").put("description", "Text to speak aloud via Android TextToSpeech"));
        ttsProps.put("lang", new JSONObject().put("type", "string").put("description", "Language tag: auto (default), ar, en, ar-EG, en-US"));
        ttsProps.put("rate", new JSONObject().put("type", "number").put("description", "Speech rate 0.5..2.0 (default 1.0)"));
        ttsProps.put("pitch", new JSONObject().put("type", "number").put("description", "Speech pitch 0.5..2.0 (default 1.0)"));
        ttsProps.put("queue", new JSONObject().put("type", "string").put("description", "Queue mode: flush (default) or add"));
        tools.put(makeToolSchema(
                "android_tts_speak",
                "Speak Arabic or English text aloud using Android TextToSpeech.",
                ttsProps,
                new JSONArray().put("text")
        ));

        JSONObject wlProps = new JSONObject();
        wlProps.put("enabled", new JSONObject().put("type", "boolean").put("description", "Optional boolean to enable (true) or disable (false) WakeLock; omit to read current state"));
        tools.put(makeToolSchema(
                "android_wakelock",
                "Enable, disable, or inspect the Android PARTIAL_WAKE_LOCK state.",
                wlProps,
                new JSONArray()
        ));

        JSONObject toastProps = new JSONObject();
        toastProps.put("message", new JSONObject().put("type", "string").put("description", "Short message to display as an Android Toast"));
        toastProps.put("long_duration", new JSONObject().put("type", "boolean").put("description", "Use LENGTH_LONG instead of LENGTH_SHORT (default false)"));
        tools.put(makeToolSchema(
                "android_toast",
                "Display a quick Android Toast popup message on screen.",
                toastProps,
                new JSONArray().put("message")
        ));

        // Phase 2 tools (Sensors, Mic Recorder, Brightness, Camera Photo)
        tools.put(makeToolSchema(
                "android_sensor_list",
                "List all available hardware sensors on the Android device (accelerometer, gyroscope, light, proximity, etc.).",
                new JSONObject(),
                new JSONArray()
        ));

        JSONObject sensorReadProps = new JSONObject();
        sensorReadProps.put("sensor", new JSONObject().put("type", "string").put("description", "Sensor alias: accelerometer, gyroscope, light, proximity, magnetic_field, pressure, gravity, rotation_vector, or numeric type"));
        sensorReadProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (500..10000, default 3000)"));
        tools.put(makeToolSchema(
                "android_sensor_read",
                "Read an instantaneous value from an Android hardware sensor.",
                sensorReadProps,
                new JSONArray().put("sensor")
        ));

        JSONObject micProps = new JSONObject();
        micProps.put("action", new JSONObject().put("type", "string").put("description", "Action: start, stop, or status"));
        micProps.put("output_path", new JSONObject().put("type", "string").put("description", "Optional output .m4a file path (default /sdcard/Download/nexus_rec_<ts>.m4a)"));
        micProps.put("max_duration_sec", new JSONObject().put("type", "integer").put("description", "Max recording duration in seconds (5..3600, default 300)"));
        tools.put(makeToolSchema(
                "android_mic_record",
                "Start, stop, or check status of microphone audio recording (.m4a).",
                micProps,
                new JSONArray().put("action")
        ));

        JSONObject brightProps = new JSONObject();
        brightProps.put("level", new JSONObject().put("type", "integer").put("description", "Optional raw screen brightness 0..255"));
        brightProps.put("percent", new JSONObject().put("type", "integer").put("description", "Optional screen brightness percentage 0..100"));
        brightProps.put("mode", new JSONObject().put("type", "string").put("description", "Optional mode: manual or auto"));
        tools.put(makeToolSchema(
                "android_brightness",
                "Read or set Android screen brightness level/percentage or auto/manual mode.",
                brightProps,
                new JSONArray()
        ));

        JSONObject camProps = new JSONObject();
        camProps.put("facing", new JSONObject().put("type", "string").put("description", "Camera facing: back (default) or front"));
        camProps.put("output_path", new JSONObject().put("type", "string").put("description", "Optional output .jpg path (default /sdcard/Download/nexus_photo_<ts>.jpg)"));
        camProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (3000..20000, default 10000)"));
        tools.put(makeToolSchema(
                "android_camera_photo",
                "Capture a still JPEG photo using the back or front camera and return its saved file path.",
                camProps,
                new JSONArray()
        ));

        return tools;
    }

    private JSONObject makeToolSchema(String name, String desc, JSONObject properties, JSONArray required)
            throws JSONException {
        JSONObject schema = new JSONObject();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (required.length() > 0) {
            schema.put("required", required);
        }
        JSONObject tool = new JSONObject();
        tool.put("name", name);
        tool.put("description", desc);
        tool.put("inputSchema", schema);
        return tool;
    }

    private static JSONObject errorJson(String msg) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("_isError", true);
        obj.put("ok", false);
        obj.put("error", msg);
        return obj;
    }

    private void ensureAlertChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "إشعارات مهام الوكيل",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            ch.setDescription("إشعارات تنبيه عند انتهاء مهام الوكيل الطويلة");
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.createNotificationChannel(ch);
            }
        }
    }

    private static String generateToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) {
            sb.append(String.format(Locale.US, "%02x", b));
        }
        return sb.toString();
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    private static String readAsciiLine(BufferedInputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(128);
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') bos.write(b);
            if (bos.size() > 16384) break;
        }
        if (b == -1 && bos.size() == 0) return null;
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static byte[] readFixed(BufferedInputStream in, int len) throws IOException {
        byte[] buf = new byte[len];
        int off = 0;
        while (off < len) {
            int r = in.read(buf, off, len - off);
            if (r < 0) break;
            off += r;
        }
        return buf;
    }

    private static void sendJson(OutputStream out, int code, String json) throws IOException {
        String reason = code == 200 ? "OK" : (code == 401 ? "Unauthorized" : (code == 403 ? "Forbidden" : "Error"));
        sendRaw(out, code, reason, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendRaw(OutputStream out, int code, String reason, String contentType, byte[] body)
            throws IOException {
        String header = "HTTP/1.1 " + code + " " + reason + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Connection: close\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.US_ASCII));
        if (body.length > 0) {
            out.write(body);
        }
        out.flush();
    }
}
