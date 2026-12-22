package com.ahmed.agyhub.mobile.browser;

import com.ahmed.agyhub.mobile.bridge.BridgeJson;
import com.ahmed.agyhub.mobile.core.BridgePolicy;
import org.json.JSONException;
import org.json.JSONObject;

/** Handlers for android_browser_wait and android_browser_interact MCP tools. */
final class BrowserInteractTools {

    private static final long POLL_INTERVAL_MS = 200L;

    private BrowserInteractTools() {}

    static JSONObject handleWait(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        String sel = args.optString("selector", "").trim();
        String text = args.optString("text", "").trim();
        String urlPart = args.optString("url_contains", "").trim();
        if (sel.isEmpty() && text.isEmpty() && urlPart.isEmpty()) {
            return BridgeJson.err("Provide at least one of selector, text, or url_contains.");
        }
        long timeoutMs = BridgePolicy.clampLong(args.optLong("timeout_ms", 10000L), 500L, 30000L);
        String js = BrowserExtraScripts.buildWaitCheckJs(sel, text, urlPart);
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start <= timeoutMs) {
            JSONObject res = parseRaw(c.evalJsSync(tabId, js, 2000L));
            if (res.optBoolean("matched", false)) {
                return res.put("elapsed_ms", System.currentTimeMillis() - start);
            }
            try { Thread.sleep(POLL_INTERVAL_MS); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return BridgeJson.err("Wait interrupted.");
            }
        }
        return BridgeJson.err("Wait timed out after " + timeoutMs + "ms.");
    }

    static JSONObject handleInteract(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        String action = args.optString("action", "").trim();
        switch (action) {
            case "select": return runSelect(c, args, tabId);
            case "press_key": return runPressKey(c, args, tabId);
            case "hover": return runHover(c, args, tabId);
            case "dialog": return handleDialog(c, args, tabId);
            case "logs": return handleLogs(c, args, tabId);
            default: return BridgeJson.err("Unknown interact action: " + action);
        }
    }

    private static JSONObject runSelect(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        String target = args.optString("target", "").trim();
        String value = args.optString("value", "");
        if (target.isEmpty()) return BridgeJson.err("target is required for select.");
        return parseRaw(c.evalJsSync(tabId, BrowserExtraScripts.buildSelectJs(target, value), 8000L));
    }

    private static JSONObject runPressKey(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        String key = args.optString("key", "").trim();
        if (key.isEmpty()) return BridgeJson.err("key is required for press_key.");
        return parseRaw(c.evalJsSync(tabId, BrowserExtraScripts.buildPressKeyJs(args.optString("target", "").trim(), key), 8000L));
    }

    private static JSONObject runHover(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        String target = args.optString("target", "").trim();
        if (target.isEmpty()) return BridgeJson.err("target is required for hover.");
        return parseRaw(c.evalJsSync(tabId, BrowserExtraScripts.buildHoverJs(target), 8000L));
    }

    private static JSONObject handleDialog(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        BrowserTabSession tab = c.resolveTab(tabId, true);
        if (tab == null) return BridgeJson.err("Tab not found: " + tabId);
        String da = args.optString("dialog_action", "status").trim();
        if (da.startsWith("auto_")) {
            tab.dialogState.setAutoMode(da.substring(5));
            return BridgeJson.ok().put("dialog", tab.dialogState.getPendingJson());
        }
        if ("accept".equals(da) || "dismiss".equals(da)) {
            String prompt = args.has("prompt_text") ? args.optString("prompt_text", "") : null;
            boolean resolved = tab.dialogState.resolve(da, prompt);
            return BridgeJson.ok().put("resolved", resolved).put("dialog", tab.dialogState.getPendingJson());
        }
        return BridgeJson.ok().put("dialog", tab.dialogState.getPendingJson());
    }

    private static JSONObject handleLogs(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        BrowserTabSession tab = c.resolveTab(tabId, true);
        if (tab == null) return BridgeJson.err("Tab not found: " + tabId);
        JSONObject out = BridgeJson.ok().put("tab_id", tab.id).put("diagnostics", tab.diagnostics.toJson());
        if (args.optBoolean("clear", false)) tab.diagnostics.clear();
        return out;
    }

    private static JSONObject parseRaw(String raw) throws JSONException {
        if (raw == null || raw.isEmpty()) return BridgeJson.err("Browser script timed out or tab not found.");
        try { return new JSONObject(raw); } catch (JSONException e) { return BridgeJson.ok().put("raw", raw); }
    }
}
