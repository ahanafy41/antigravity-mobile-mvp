package com.ahmed.agyhub.mobile.ui;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.bridge.AndroidBridgeServer;

import org.json.JSONArray;
import org.json.JSONObject;

public final class BridgeDiagnostics {

    private BridgeDiagnostics() {}

    public static String runFullReport() {
        AndroidBridgeServer b = HubService.activeBridge;
        if (b == null || b.getPort() <= 0) return "[فشل] جسر أندرويد غير شغال حالياً. أعد تشغيل الخادم.";

        StringBuilder sb = new StringBuilder();
        int[] counts = {0, 0}; // [passed, failed]
        String base = "http://127.0.0.1:" + b.getPort();
        String auth = "Bearer " + b.getAuthToken();

        checkHealth(base, b.getPort(), sb, counts);
        checkAuthRejection(base, sb, counts);
        checkInitialize(base, auth, sb, counts);
        checkToolsList(base, auth, sb, counts);
        checkLiveTools(base, auth, sb, counts);

        sb.insert(0, "نتيجة التشخيص الذاتي: نجح " + counts[0] + " | فشل " + counts[1] + "\n\n");
        return sb.toString().trim();
    }

    private static void checkHealth(String base, int port, StringBuilder sb, int[] c) {
        try {
            DiagHttpClient.HttpResult hr = DiagHttpClient.request("GET", base + "/health", null, null);
            JSONObject obj = new JSONObject(hr.body);
            if (hr.code == 200 && obj.optBoolean("ok")) {
                c[0]++;
                sb.append("[نجح] فحص الصحة (/health): منفذ ").append(port).append("، نسخة ").append(obj.optString("version", "?")).append('\n');
            } else { c[1]++; sb.append("[فشل] /health كود ").append(hr.code).append('\n'); }
        } catch (Exception e) { c[1]++; sb.append("[فشل] /health: ").append(e.getMessage()).append('\n'); }
    }

    private static void checkAuthRejection(String base, StringBuilder sb, int[] c) {
        try {
            DiagHttpClient.HttpResult hr = DiagHttpClient.request("POST", base + "/mcp", null, "{\"jsonrpc\":\"2.0\",\"id\":0,\"method\":\"ping\"}");
            if (hr.code == 401) { c[0]++; sb.append("[نجح] حماية التوكن (رفض الطلب بدون Bearer بكود 401)\n"); }
            else { c[1]++; sb.append("[فشل] حماية التوكن أعادت كود ").append(hr.code).append('\n'); }
        } catch (Exception e) { c[1]++; sb.append("[فشل] اختبار التوكن: ").append(e.getMessage()).append('\n'); }
    }

    private static void checkInitialize(String base, String auth, StringBuilder sb, int[] c) {
        try {
            DiagHttpClient.HttpResult hr = DiagHttpClient.request("POST", base + "/mcp", auth, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\"}");
            String ver = new JSONObject(hr.body).getJSONObject("result").getJSONObject("serverInfo").optString("version");
            c[0]++; sb.append("[نجح] MCP initialize: android-bridge v").append(ver).append('\n');
        } catch (Exception e) { c[1]++; sb.append("[فشل] MCP initialize: ").append(e.getMessage()).append('\n'); }
    }

    private static void checkToolsList(String base, String auth, StringBuilder sb, int[] c) {
        try {
            DiagHttpClient.HttpResult hr = DiagHttpClient.request("POST", base + "/mcp", auth, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}");
            JSONArray tools = new JSONObject(hr.body).getJSONObject("result").getJSONArray("tools");
            if (tools.length() == 23) { c[0]++; sb.append("[نجح] MCP tools/list: تم التحقق من جميع الـ 23 أداة.\n"); }
            else { c[1]++; sb.append("[فشل] MCP tools/list أعاد ").append(tools.length()).append(" أداة بدل 23.\n"); }
        } catch (Exception e) { c[1]++; sb.append("[فشل] MCP tools/list: ").append(e.getMessage()).append('\n'); }
    }

    private static void checkLiveTools(String base, String auth, StringBuilder sb, int[] c) {
        String[] liveTools = {"android_battery_status", "android_network_status", "android_wifi_info", "android_apps_list", "android_volume"};
        for (int i = 0; i < liveTools.length; i++) {
            String tool = liveTools[i];
            try {
                String payload = "{\"jsonrpc\":\"2.0\",\"id\":" + (10 + i) + ",\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool + "\",\"arguments\":{}}}";
                DiagHttpClient.HttpResult hr = DiagHttpClient.request("POST", base + "/mcp", auth, payload);
                JSONObject res = new JSONObject(hr.body).getJSONObject("result");
                if (!res.optBoolean("isError", true)) { c[0]++; sb.append("[نجح] ").append(tool).append('\n'); }
                else { c[1]++; sb.append("[فشل] ").append(tool).append(": ").append(res.getJSONArray("content").getJSONObject(0).optString("text")).append('\n'); }
            } catch (Exception e) { c[1]++; sb.append("[فشل] ").append(tool).append(": ").append(e.getMessage()).append('\n'); }
        }
    }
}
