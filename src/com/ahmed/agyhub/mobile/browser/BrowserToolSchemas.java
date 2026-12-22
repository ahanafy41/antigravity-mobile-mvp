package com.ahmed.agyhub.mobile.browser;

import com.ahmed.agyhub.mobile.bridge.BridgeJson;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** MCP tool schema definitions for the multi-tab built-in Android WebView browser. */
public final class BrowserToolSchemas {

    private static final String TAB_DESC = "Optional tab_id (defaults to agent/active tab)";

    private BrowserToolSchemas() {}

    public static void append(JSONArray tools) throws JSONException {
        JSONObject openP = new JSONObject().put("url", s("HTTP/HTTPS URL to open"))
                .put("wait_ms", i("Max ms to wait for load (1000..45000, default 15000)"))
                .put("show_tab", b("Switch UI to Browser tab and show this tab (default false)"))
                .put("desktop_mode", b("Use desktop Chrome User-Agent + 1280px desktop viewport"))
                .put("new_tab", b("Open in a new isolated agent tab without stealing user focus (default false)"))
                .put("tab_id", s(TAB_DESC));
        tools.put(BridgeJson.makeToolSchema("android_browser_open",
                "Open a URL in the built-in multi-tab Chromium WebView browser (supports desktop_mode and new_tab).",
                openP, new JSONArray().put("url")));

        JSONObject tabsP = new JSONObject()
                .put("action", s("list (default), new, switch, close, or desktop"))
                .put("tab_id", s("Target tab_id for switch, close, or desktop"))
                .put("url", s("Optional HTTP/HTTPS URL to load when action=new"))
                .put("desktop_mode", b("Desktop mode state when action=new or action=desktop"))
                .put("show_tab", b("Show newly created tab in UI when action=new (default false)"))
                .put("wait_ms", i("Max ms to wait when opening url in action=new"));
        tools.put(BridgeJson.makeToolSchema("android_browser_tabs",
                "Manage multiple tabs in the built-in browser: list, open new isolated tab, switch, close, or toggle desktop mode.",
                tabsP, new JSONArray()));

        JSONObject snapP = new JSONObject().put("tab_id", s(TAB_DESC))
                .put("max_elements", i("Max interactive elements to index e1..eN (default 80)"))
                .put("max_text", i("Max visible page text chars to return (default 8000)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_snapshot",
                "Get accessible DOM/ARIA snapshot of a browser tab with visible text and clickable ref IDs.",
                snapP, new JSONArray()));

        JSONObject clickP = new JSONObject().put("tab_id", s(TAB_DESC))
                .put("target", s("Element ref from snapshot (e.g. e3) or CSS selector"));
        tools.put(BridgeJson.makeToolSchema("android_browser_click",
                "Click a button, link, or interactive element in a browser tab.",
                clickP, new JSONArray().put("target")));

        JSONObject fillP = new JSONObject().put("tab_id", s(TAB_DESC))
                .put("target", s("Input/textarea ref (e.g. e2) or CSS selector"))
                .put("value", s("Text value to type"))
                .put("submit", b("Submit form or press Enter after filling (default false)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_fill",
                "Fill an input or textarea in a browser tab (supports React/Vue controlled inputs).",
                fillP, new JSONArray().put("target").put("value")));

        JSONObject scrollP = new JSONObject().put("tab_id", s(TAB_DESC))
                .put("direction", s("down (default), up, top, or bottom"))
                .put("amount", i("Pixels to scroll for up/down (default 600)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_scroll",
                "Scroll a page in the built-in browser.", scrollP, new JSONArray()));

        JSONObject evalP = new JSONObject().put("tab_id", s(TAB_DESC))
                .put("script", s("JavaScript expression or IIFE to evaluate"))
                .put("timeout_ms", i("Timeout in ms (1000..30000, default 10000)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_eval",
                "Evaluate custom JavaScript in a browser tab and return the result.",
                evalP, new JSONArray().put("script")));

        JSONObject shotP = new JSONObject().put("tab_id", s(TAB_DESC))
                .put("output_path", s("Optional PNG output path (e.g. /root/workspace/page.png)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_screenshot",
                "Capture a PNG screenshot of a browser tab.", shotP, new JSONArray()));

        JSONObject navP = new JSONObject().put("tab_id", s(TAB_DESC))
                .put("action", s("status (default), back, forward, reload, show, clear, desktop_on, or desktop_off"));
        tools.put(BridgeJson.makeToolSchema("android_browser_nav",
                "Check status, navigate back/forward/reload, toggle desktop mode, show tab, or clear session.",
                navP, new JSONArray()));
        BrowserExtraSchemas.append(tools);
    }

    private static JSONObject s(String d) throws JSONException { return new JSONObject().put("type", "string").put("description", d); }
    private static JSONObject i(String d) throws JSONException { return new JSONObject().put("type", "integer").put("description", d); }
    private static JSONObject b(String d) throws JSONException { return new JSONObject().put("type", "boolean").put("description", d); }
}
