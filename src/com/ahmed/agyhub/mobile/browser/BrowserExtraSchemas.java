package com.ahmed.agyhub.mobile.browser;

import com.ahmed.agyhub.mobile.bridge.BridgeJson;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** MCP schemas for wait, select/press_key/hover/dialog/logs browser tools. */
final class BrowserExtraSchemas {

    private BrowserExtraSchemas() {}

    static void append(JSONArray tools) throws JSONException {
        JSONObject waitP = new JSONObject()
                .put("tab_id", s("Optional tab_id (defaults to agent/active tab)"))
                .put("selector", s("CSS selector or ref to wait for"))
                .put("text", s("Visible page text substring to wait for"))
                .put("url_contains", s("URL substring to wait for"))
                .put("timeout_ms", i("Max wait ms (500..30000, default 10000)"));
        tools.put(BridgeJson.makeToolSchema("android_browser_wait",
                "Wait until a CSS selector, visible text, or URL substring appears in a browser tab.",
                waitP, new JSONArray()));

        JSONObject actP = new JSONObject()
                .put("tab_id", s("Optional tab_id (defaults to agent/active tab)"))
                .put("action", s("select, press_key, hover, dialog, or logs"))
                .put("target", s("Element ref (e.g. e3) or CSS selector"))
                .put("value", s("Option value or label for action=select"))
                .put("key", s("Key name for action=press_key (Enter, Escape, Tab, ArrowDown, ArrowUp)"))
                .put("dialog_action", s("status (default), accept, dismiss, auto_accept, auto_dismiss, or auto_none"))
                .put("prompt_text", s("Optional prompt input when dialog_action=accept"))
                .put("clear", b("Clear buffered console/HTTP logs after reading when action=logs"));
        tools.put(BridgeJson.makeToolSchema("android_browser_interact",
                "Advanced browser interactions: select option, press key, hover, handle JS dialogs, or read console/HTTP logs.",
                actP, new JSONArray().put("action")));
    }

    private static JSONObject s(String d) throws JSONException { return new JSONObject().put("type", "string").put("description", d); }
    private static JSONObject i(String d) throws JSONException { return new JSONObject().put("type", "integer").put("description", d); }
    private static JSONObject b(String d) throws JSONException { return new JSONObject().put("type", "boolean").put("description", d); }
}
