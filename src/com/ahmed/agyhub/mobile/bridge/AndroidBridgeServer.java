package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.content.SharedPreferences;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Thin loopback-only authenticated Android Bridge router exposing:
 *  - Official MCP JSON-RPC 2.0 over HTTP (POST /mcp) with 23 Android tools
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
    public static final String PREF_WIFI = "allow_wifi";
    public static final String PREF_DIALOG = "allow_dialog";
    public static final String PREF_APPS = "allow_apps";

    private static final int PORT_START = 4435;
    private static final int PORT_END = 4450;

    private final String authToken;
    private final AndroidCoreTools coreTools;
    private final AndroidHardwareTools hardwareTools;
    private final AndroidPhase2Tools phase2Tools;
    private final AndroidPhase3Tools phase3Tools;

    private volatile boolean running = false;
    private volatile int port = -1;
    private ServerSocket serverSocket;
    private ExecutorService pool;

    public AndroidBridgeServer(Context ctx) {
        Context appCtx = ctx.getApplicationContext();
        this.authToken = generateToken();
        this.coreTools = new AndroidCoreTools(appCtx);
        this.hardwareTools = new AndroidHardwareTools(appCtx);
        this.phase2Tools = new AndroidPhase2Tools(appCtx);
        this.phase3Tools = new AndroidPhase3Tools(appCtx);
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
        if (serverSocket == null) return false;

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
            byte[] bodyBytes = (contentLen > 0 && contentLen <= 2 * 1024 * 1024)
                    ? readFixed(in, contentLen) : new byte[0];
            String bodyStr = new String(bodyBytes, StandardCharsets.UTF_8);

            if ("GET".equals(method) && "/health".equals(path)) {
                sendJson(out, 200, "{\"ok\":true,\"status\":\"ok\",\"version\":\"0.6.2\",\"port\":" + port + "}");
                return;
            }

            String authHeader = headers.get("authorization");
            if (!BridgePolicy.constantTimeEquals(authHeader, "Bearer " + authToken)) {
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

            JSONObject resp = new JSONObject().put("jsonrpc", "2.0");
            if (id != null) resp.put("id", id);

            if ("initialize".equals(method)) {
                JSONObject info = new JSONObject().put("name", "android-bridge").put("version", "0.6.2");
                JSONObject caps = new JSONObject().put("tools", new JSONObject());
                JSONObject result = new JSONObject()
                        .put("protocolVersion", "2024-11-05")
                        .put("capabilities", caps)
                        .put("serverInfo", info);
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
                resp.put("result", new JSONObject().put("tools", buildToolSchemas()));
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

                JSONArray content = new JSONArray().put(
                        new JSONObject().put("type", "text").put("text", callOut.toString(2)));
                resp.put("result", new JSONObject().put("content", content).put("isError", isErr));
                sendJson(out, 200, resp.toString());
                return;
            }

            resp.put("error", new JSONObject().put("code", -32601).put("message", "Method not found: " + method));
            sendJson(out, 200, resp.toString());
        } catch (JSONException e) {
            sendJson(out, 400, "{\"jsonrpc\":\"2.0\",\"error\":{\"code\":-32700,\"message\":\"Invalid JSON\"}}");
        }
    }

    private void handleRestApi(OutputStream out, String method, String path, String bodyStr) throws IOException {
        try {
            JSONObject args = bodyStr.trim().isEmpty() ? new JSONObject() : new JSONObject(bodyStr);
            String toolName = mapRestEndpoint(method, path, args);
            if (toolName == null) {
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

    private static String mapRestEndpoint(String method, String path, JSONObject args) {
        switch (path) {
            case "/api/battery": return "android_battery_status";
            case "/api/network": return "android_network_status";
            case "/api/clipboard":
                return "POST".equals(method) && args.has("text")
                        ? "android_clipboard_write" : "android_clipboard_read";
            case "/api/notify": return "android_notify";
            case "/api/open": return "android_open_intent";
            case "/api/torch": return "android_torch";
            case "/api/vibrate": return "android_vibrate";
            case "/api/location": return "android_location";
            case "/api/volume": return "android_volume";
            case "/api/tts": return "android_tts_speak";
            case "/api/wakelock": return "android_wakelock";
            case "/api/toast": return "android_toast";
            case "/api/sensors": return "android_sensor_list";
            case "/api/sensor": return "android_sensor_read";
            case "/api/mic": return "android_mic_record";
            case "/api/brightness": return "android_brightness";
            case "/api/photo": return "android_camera_photo";
            case "/api/wifi/info": return "android_wifi_info";
            case "/api/wifi/scan": return "android_wifi_scan";
            case "/api/dialog": return "android_dialog";
            case "/api/apps": return "android_apps_list";
            case "/api/apps/launch": return "android_app_launch";
            default: return null;
        }
    }

    public JSONObject invokeTool(String name, JSONObject args) throws JSONException {
        switch (name) {
            case "android_battery_status": return coreTools.getBatteryStatus();
            case "android_network_status": return coreTools.getNetworkStatus();
            case "android_clipboard_read": return coreTools.readClipboard();
            case "android_clipboard_write": return coreTools.writeClipboard(args.optString("text", ""));
            case "android_notify":
                return coreTools.sendLocalNotification(
                        args.optString("title", "Nexus Shell"), args.optString("message", ""));
            case "android_open_intent": return coreTools.openSafeIntent(args.optString("target", ""));
            case "android_torch": return hardwareTools.setTorch(args);
            case "android_vibrate": return hardwareTools.vibrate(args);
            case "android_location": return hardwareTools.getLocation(args);
            case "android_volume": return hardwareTools.handleVolume(args);
            case "android_tts_speak": return hardwareTools.speakTts(args);
            case "android_wakelock": return hardwareTools.handleWakeLock(args);
            case "android_toast": return hardwareTools.showToast(args);
            case "android_sensor_list": return phase2Tools.listSensors();
            case "android_sensor_read": return phase2Tools.readSensor(args);
            case "android_mic_record": return phase2Tools.handleMicRecord(args);
            case "android_brightness": return phase2Tools.handleBrightness(args);
            case "android_camera_photo": return phase2Tools.capturePhoto(args);
            case "android_wifi_info": return phase3Tools.getWifiInfo();
            case "android_wifi_scan": return phase3Tools.scanWifi();
            case "android_dialog": return phase3Tools.showDialog(args);
            case "android_apps_list": return phase3Tools.listApps(args);
            case "android_app_launch": return phase3Tools.launchApp(args);
            default: return BridgeJson.err("Unknown tool: " + name);
        }
    }

    private JSONArray buildToolSchemas() throws JSONException {
        JSONArray tools = new JSONArray();
        coreTools.appendSchemas(tools);
        hardwareTools.appendSchemas(tools);
        phase2Tools.appendSchemas(tools);
        phase3Tools.appendSchemas(tools);
        return tools;
    }

    private static String readAsciiLine(BufferedInputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(128);
        int prev = -1;
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (prev == '\r') bos.write(prev);
            if (b != '\r') bos.write(b);
            prev = b;
            if (bos.size() > 16384) break;
        }
        if (b == -1 && bos.size() == 0) return null;
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static byte[] readFixed(BufferedInputStream in, int length) throws IOException {
        byte[] out = new byte[length];
        int off = 0;
        while (off < length) {
            int n = in.read(out, off, length - off);
            if (n < 0) break;
            off += n;
        }
        if (off == length) return out;
        byte[] trimmed = new byte[off];
        System.arraycopy(out, 0, trimmed, 0, off);
        return trimmed;
    }

    private static void sendJson(OutputStream out, int code, String json) throws IOException {
        String status = code == 200 ? "OK" : (code == 401 ? "Unauthorized"
                : (code == 403 ? "Forbidden" : (code == 404 ? "Not Found"
                : (code == 405 ? "Method Not Allowed" : "Bad Request"))));
        sendRaw(out, code, status, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendRaw(OutputStream out, int code, String status, String contentType, byte[] body)
            throws IOException {
        String header = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Connection: close\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.US_ASCII));
        if (body.length > 0) out.write(body);
        out.flush();
    }

    private static String generateToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
        return sb.toString();
    }
}
