package com.ahmed.agyhub.mobile.ui;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.bridge.AndroidBridgeServer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * In-app Self-Diagnostic Suite that runs live loopback HTTP MCP JSON-RPC 2.0 tests
 * against AndroidBridgeServer (auth rejection, initialize, tools/list 23 tools, live tool calls).
 */
public final class BridgeDiagnostics {

    private BridgeDiagnostics() {}

    public static String runFullReport() {
        AndroidBridgeServer b = HubService.activeBridge;
        if (b == null || b.getPort() <= 0) {
            return "[فشل] جسر أندرويد غير شغال حالياً. أعد تشغيل الخادم.";
        }

        StringBuilder sb = new StringBuilder();
        int passed = 0;
        int failed = 0;
        String base = "http://127.0.0.1:" + b.getPort();
        String auth = "Bearer " + b.getAuthToken();

        // 1. Health endpoint
        try {
            HttpResult hr = httpRequest("GET", base + "/health", null, null);
            JSONObject obj = new JSONObject(hr.body);
            if (hr.code == 200 && obj.optBoolean("ok")) {
                passed++;
                sb.append("[نجح] فحص الصحة (/health): منفذ ").append(b.getPort())
                        .append("، نسخة ").append(obj.optString("version", "?")).append('\n');
            } else {
                failed++;
                sb.append("[فشل] /health كود ").append(hr.code).append('\n');
            }
        } catch (Exception e) {
            failed++;
            sb.append("[فشل] /health: ").append(e.getMessage()).append('\n');
        }

        // 2. Auth rejection without token
        try {
            HttpResult hr = httpRequest("POST", base + "/mcp", null, "{\"jsonrpc\":\"2.0\",\"id\":0,\"method\":\"ping\"}");
            if (hr.code == 401) {
                passed++;
                sb.append("[نجح] حماية التوكن (رفض الطلب بدون Bearer بكود 401)\n");
            } else {
                failed++;
                sb.append("[فشل] حماية التوكن أعادت كود ").append(hr.code).append('\n');
            }
        } catch (Exception e) {
            failed++;
            sb.append("[فشل] اختبار التوكن: ").append(e.getMessage()).append('\n');
        }

        // 3. MCP initialize
        try {
            HttpResult hr = httpRequest("POST", base + "/mcp", auth,
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\"}");
            JSONObject obj = new JSONObject(hr.body);
            String ver = obj.getJSONObject("result").getJSONObject("serverInfo").optString("version");
            passed++;
            sb.append("[نجح] MCP initialize: android-bridge v").append(ver).append('\n');
        } catch (Exception e) {
            failed++;
            sb.append("[فشل] MCP initialize: ").append(e.getMessage()).append('\n');
        }

        // 4. MCP tools/list expecting 23 tools
        try {
            HttpResult hr = httpRequest("POST", base + "/mcp", auth,
                    "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}");
            JSONArray tools = new JSONObject(hr.body).getJSONObject("result").getJSONArray("tools");
            if (tools.length() == 23) {
                passed++;
                sb.append("[نجح] MCP tools/list: تم التحقق من جميع الـ 23 أداة.\n");
            } else {
                failed++;
                sb.append("[فشل] MCP tools/list أعاد ").append(tools.length()).append(" أداة بدل 23.\n");
            }
        } catch (Exception e) {
            failed++;
            sb.append("[فشل] MCP tools/list: ").append(e.getMessage()).append('\n');
        }

        // 5. Live tool checks via MCP tools/call
        String[] liveTools = {
                "android_battery_status",
                "android_network_status",
                "android_wifi_info",
                "android_apps_list",
                "android_volume"
        };
        for (int i = 0; i < liveTools.length; i++) {
            String tool = liveTools[i];
            try {
                String payload = "{\"jsonrpc\":\"2.0\",\"id\":" + (10 + i)
                        + ",\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool + "\",\"arguments\":{}}}";
                HttpResult hr = httpRequest("POST", base + "/mcp", auth, payload);
                JSONObject res = new JSONObject(hr.body).getJSONObject("result");
                boolean isErr = res.optBoolean("isError", true);
                if (!isErr) {
                    passed++;
                    sb.append("[نجح] ").append(tool).append('\n');
                } else {
                    failed++;
                    sb.append("[فشل] ").append(tool).append(": ")
                            .append(res.getJSONArray("content").getJSONObject(0).optString("text")).append('\n');
                }
            } catch (Exception e) {
                failed++;
                sb.append("[فشل] ").append(tool).append(": ").append(e.getMessage()).append('\n');
            }
        }

        sb.insert(0, "نتيجة التشخيص الذاتي: نجح " + passed + " | فشل " + failed + "\n\n");
        return sb.toString().trim();
    }

    private static final class HttpResult {
        final int code;
        final String body;

        HttpResult(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private static HttpResult httpRequest(String method, String urlStr, String authHeader, String body)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod(method);
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(8000);
            if (authHeader != null) {
                conn.setRequestProperty("Authorization", authHeader);
            }
            if (body != null) {
                byte[] data = body.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setFixedLengthStreamingMode(data.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(data);
                }
            }
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            String respBody = "";
            if (is != null) {
                try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
                    respBody = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return new HttpResult(code, respBody);
        } finally {
            conn.disconnect();
        }
    }
}
