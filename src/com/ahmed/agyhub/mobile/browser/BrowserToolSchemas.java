package com.ahmed.agyhub.mobile.browser;

import com.ahmed.agyhub.mobile.bridge.BridgeJson;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * MCP tool schema definitions for the built-in Android WebView browser.
 */
public final class BrowserToolSchemas {

    private BrowserToolSchemas() {}

    public static void append(JSONArray tools) throws JSONException {
        JSONObject openP = new JSONObject();
        openP.put("url", s("HTTP/HTTPS URL to open in the built-in browser"));
        openP.put("wait_ms", i("Max ms to wait for page load (1000..45000, default 15000)"));
        openP.put("show_tab", b("Switch UI to the built-in Browser tab (default false)"));
        openP.put("desktop_mode", b("Use desktop Chrome User-Agent (default false)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_open",
                "Open a URL in the built-in in-app Chromium WebView browser without external Chrome.",
                openP, new JSONArray().put("url")));

        JSONObject snapP = new JSONObject();
        snapP.put("max_elements", i("Max interactive elements to index with ref IDs e1..eN (default 80)"));
        snapP.put("max_text", i("Max visible page text characters to return (default 8000)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_snapshot",
                "Get accessible DOM/ARIA snapshot of the built-in browser page with visible text and clickable ref IDs (e1, e2, ...).",
                snapP, new JSONArray()));

        JSONObject clickP = new JSONObject();
        clickP.put("target", s("Element ref from android_browser_snapshot (e.g. e3) or CSS selector"));
        tools.put(BridgeJson.makeToolSchema("android_browser_click",
                "Click a button, link, or interactive element in the built-in browser.",
                clickP, new JSONArray().put("target")));

        JSONObject fillP = new JSONObject();
        fillP.put("target", s("Input/textarea ref (e.g. e2) or CSS selector"));
        fillP.put("value", s("Text value to type into the field"));
        fillP.put("submit", b("Submit form or press Enter after filling (default false)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_fill",
                "Fill an input or textarea in the built-in browser (supports React/Vue controlled inputs).",
                fillP, new JSONArray().put("target").put("value")));

        JSONObject scrollP = new JSONObject();
        scrollP.put("direction", s("down (default), up, top, or bottom"));
        scrollP.put("amount", i("Pixels to scroll for up/down (default 600)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_scroll",
                "Scroll the current page in the built-in browser.", scrollP, new JSONArray()));

        JSONObject evalP = new JSONObject();
        evalP.put("script", s("JavaScript expression or IIFE to evaluate in the active page"));
        evalP.put("timeout_ms", i("Timeout in ms (1000..30000, default 10000)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_eval",
                "Evaluate custom JavaScript in the built-in browser and return the result.",
                evalP, new JSONArray().put("script")));

        JSONObject shotP = new JSONObject();
        shotP.put("output_path", s("Optional PNG output path (e.g. /root/workspace/page.png)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_screenshot",
                "Capture a PNG screenshot of the built-in browser page.", shotP, new JSONArray()));

        JSONObject navP = new JSONObject();
        navP.put("action", s("status (default), back, forward, reload, show, or clear"));
        tools.put(BridgeJson.makeToolSchema("android_browser_nav",
                "Check status, navigate back/forward/reload, show tab, or clear cookies/session of the built-in browser.",
                navP, new JSONArray()));
    }

    private static JSONObject s(String desc) throws JSONException {
        return new JSONObject().put("type", "string").put("description", desc);
    }

    private static JSONObject i(String desc) throws JSONException {
        return new JSONObject().put("type", "integer").put("description", desc);
    }

    private static JSONObject b(String desc) throws JSONException {
        return new JSONObject().put("type", "boolean").put("description", desc);
    }
}
