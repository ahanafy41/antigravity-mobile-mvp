package com.ahmed.agyhub.mobile.bridge;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class Phase3Schemas {

    private Phase3Schemas() {
    }

    public static void append(JSONArray tools) throws JSONException {
        tools.put(BridgeJson.makeToolSchema("android_wifi_info",
                "Read current Android Wi-Fi connection info (SSID, BSSID, RSSI, link speed, frequency, IP address).",
                new JSONObject(), new JSONArray()));
        tools.put(BridgeJson.makeToolSchema("android_wifi_scan",
                "Scan nearby Wi-Fi networks sorted by signal strength (requires ACCESS_FINE_LOCATION).",
                new JSONObject(), new JSONArray()));

        JSONObject dlgProps = new JSONObject();
        dlgProps.put("type", new JSONObject().put("type", "string").put("description", "confirm (default), text, or choice"));
        dlgProps.put("title", new JSONObject().put("type", "string").put("description", "Dialog title"));
        dlgProps.put("message", new JSONObject().put("type", "string").put("description", "Dialog prompt message"));
        dlgProps.put("hint", new JSONObject().put("type", "string").put("description", "Input placeholder for type=text"));
        dlgProps.put("default_value", new JSONObject().put("type", "string").put("description", "Default input text for type=text"));
        dlgProps.put("options", new JSONObject().put("type", "array").put("items", new JSONObject().put("type", "string"))
                .put("description", "List of choices for type=choice"));
        dlgProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (5000..180000, default 60000)"));
        tools.put(BridgeJson.makeToolSchema("android_dialog",
                "Show an accessible native Android dialog (confirm/text/choice) while Antigravity is in the foreground.",
                dlgProps, new JSONArray()));

        JSONObject appsProps = new JSONObject();
        appsProps.put("query", new JSONObject().put("type", "string").put("description", "Optional search filter by app name or package"));
        appsProps.put("limit", new JSONObject().put("type", "integer").put("description", "Max apps to return (1..500, default 100)"));
        tools.put(BridgeJson.makeToolSchema("android_apps_list",
                "List installed launchable Android applications.", appsProps, new JSONArray()));

        JSONObject launchProps = new JSONObject();
        launchProps.put("package_name", new JSONObject().put("type", "string").put("description", "Android package name to launch"));
        tools.put(BridgeJson.makeToolSchema("android_app_launch",
                "Launch an installed Android app by package name.", launchProps, new JSONArray().put("package_name")));
    }
}
