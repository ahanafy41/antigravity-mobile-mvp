package com.ahmed.agyhub.mobile.bridge;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class CoreToolSchemas {

    private CoreToolSchemas() {
    }

    public static void append(JSONArray tools) throws JSONException {
        tools.put(BridgeJson.makeToolSchema("android_battery_status",
                "Read Android device battery percentage, charging state, charger type, temperature, and WakeLock state.",
                new JSONObject(), new JSONArray()));
        tools.put(BridgeJson.makeToolSchema("android_network_status",
                "Read Android network connectivity status (connected, Wi-Fi/cellular, VPN, metered).",
                new JSONObject(), new JSONArray()));
        tools.put(BridgeJson.makeToolSchema("android_clipboard_read",
                "Read the current Android clipboard text (requires app in foreground on Android 10+).",
                new JSONObject(), new JSONArray()));

        JSONObject clipWriteProps = new JSONObject();
        clipWriteProps.put("text", new JSONObject().put("type", "string").put("description", "Text to copy to Android clipboard"));
        tools.put(BridgeJson.makeToolSchema("android_clipboard_write",
                "Write text to the Android system clipboard.", clipWriteProps, new JSONArray().put("text")));

        JSONObject notifyProps = new JSONObject();
        notifyProps.put("title", new JSONObject().put("type", "string").put("description", "Notification title"));
        notifyProps.put("message", new JSONObject().put("type", "string").put("description", "Notification message body"));
        tools.put(BridgeJson.makeToolSchema("android_notify",
                "Send a local Android notification to alert the user when a long task completes.",
                notifyProps, new JSONArray().put("message")));

        JSONObject openProps = new JSONObject();
        openProps.put("target", new JSONObject().put("type", "string")
                .put("description", "https:// URL or /sdcard/... or /storage/... or /ext_sd/... file path"));
        tools.put(BridgeJson.makeToolSchema("android_open_intent",
                "Open an http/https URL or local storage file via safe content:// ACTION_VIEW Intent.",
                openProps, new JSONArray().put("target")));
    }
}
