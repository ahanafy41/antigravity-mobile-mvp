package com.ahmed.agyhub.mobile.bridge;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;

public final class BridgeRestRouter {

    private BridgeRestRouter() {
    }

    public static void handle(OutputStream out, String method, String path, String bodyStr,
                              BridgeToolDispatcher dispatcher) throws IOException {
        try {
            JSONObject args = bodyStr.trim().isEmpty() ? new JSONObject() : new JSONObject(bodyStr);
            String toolName = mapEndpoint(method, path, args);
            if (toolName == null) {
                BridgeHttpCodec.sendJson(out, 404, "{\"ok\":false,\"error\":\"unknown api endpoint\"}");
                return;
            }
            JSONObject res = dispatcher.invoke(toolName, args);
            boolean isErr = res.optBoolean("_isError", false);
            res.remove("_isError");
            BridgeHttpCodec.sendJson(out, isErr ? 403 : 200, res.toString());
        } catch (JSONException e) {
            BridgeHttpCodec.sendJson(out, 400, "{\"ok\":false,\"error\":\"invalid json body\"}");
        }
    }

    private static String mapEndpoint(String method, String path, JSONObject args) {
        switch (path) {
            case "/api/battery": return "android_battery_status";
            case "/api/network": return "android_network_status";
            case "/api/clipboard":
                return "POST".equals(method) && args.has("text") ? "android_clipboard_write" : "android_clipboard_read";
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
}
