package com.ahmed.agyhub.mobile.browser;

import android.content.Context;
import com.ahmed.agyhub.mobile.bridge.BridgeJson;
import com.ahmed.agyhub.mobile.bridge.BridgeOutputFileResolver;
import com.ahmed.agyhub.mobile.core.BridgePolicy;
import com.ahmed.agyhub.mobile.core.BrowserTabPolicy;
import com.ahmed.agyhub.mobile.core.BrowserUrlPolicy;
import java.io.File;
import org.json.JSONException;
import org.json.JSONObject;

/** MCP tool handlers for the multi-tab built-in Android WebView browser. */
public final class BrowserBridgeTools {

    private final Context appCtx;

    public BrowserBridgeTools(Context ctx) { this.appCtx = ctx.getApplicationContext(); }

    public JSONObject invoke(String name, JSONObject args) throws JSONException {
        InAppBrowserController c = BrowserRegistry.getController();
        if (c == null) return BridgeJson.err("Built-in browser is unavailable (open Antigravity app first).");
        String tabId = args.optString("tab_id", "").trim();
        switch (name) {
            case "android_browser_open": return handleOpen(c, args, tabId);
            case "android_browser_tabs": return BrowserTabsBridgeHandler.handleTabs(appCtx, c, args);
            case "android_browser_snapshot": return parseJsJson(c.evalJsSync(tabId, BrowserScripts.buildSnapshotJs(
                    BridgePolicy.clampInt(args.optInt("max_elements", 80), 10, 250),
                    BridgePolicy.clampInt(args.optInt("max_text", 8000), 500, 30000)), 10000L));
            case "android_browser_click": return runTargetJs(c, args, tabId, false);
            case "android_browser_fill": return runTargetJs(c, args, tabId, true);
            case "android_browser_scroll": return parseJsJson(c.evalJsSync(tabId, BrowserScripts.buildScrollJs(
                    args.optString("direction", "down").trim(),
                    BridgePolicy.clampInt(args.optInt("amount", 600), 50, 5000)), 5000L));
            case "android_browser_eval": return handleEval(c, args, tabId);
            case "android_browser_screenshot": return handleScreenshot(c, args, tabId);
            case "android_browser_nav": return BrowserTabsBridgeHandler.handleNav(appCtx, c, args, tabId);
            case "android_browser_wait": return BrowserInteractTools.handleWait(c, args, tabId);
            case "android_browser_interact": return BrowserInteractTools.handleInteract(c, args, tabId);
            default: return BridgeJson.err("Unknown browser tool: " + name);
        }
    }

    private JSONObject handleOpen(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        String safeUrl = BrowserUrlPolicy.normalizeHttpUrl(args.optString("url", ""));
        if (safeUrl == null) return BridgeJson.err("Invalid or disallowed URL (only http/https supported).");
        long waitMs = BridgePolicy.clampLong(args.optLong("wait_ms", 15000L), 1000L, 45000L);
        Boolean desktopOpt = args.has("desktop_mode") ? Boolean.valueOf(args.optBoolean("desktop_mode", false)) : null;
        boolean showTab = BrowserPrefs.isAutoShowAgentTab(appCtx);
        boolean needNew = args.optBoolean("new_tab", false) || (tabId.isEmpty() && !c.hasAgentTab());
        BrowserTabSession tab = needNew
                ? c.createTabSync("agent", Boolean.TRUE.equals(desktopOpt), showTab) : c.resolveTab(tabId, true);
        if (tab == null) return BridgeJson.err(needNew
                ? "Max tabs limit reached (" + BrowserTabPolicy.MAX_TABS + ")." : "Tab not found: " + tabId);
        if (showTab) { c.switchTabSync(tab.id); BrowserRegistry.requestShowTab(); }
        boolean done = c.navigateAndWait(tab, safeUrl, waitMs, desktopOpt);
        return BridgeJson.ok().put("tab_id", tab.id).put("desktop_mode", tab.desktopMode).put("shown", showTab)
                .put("url", tab.url).put("title", tab.title).put("loaded", done).put("loading", tab.loading)
                .put("error", tab.lastError).put("tab_count", c.listTabs().size());
    }

    private JSONObject runTargetJs(InAppBrowserController c, JSONObject args, String tabId, boolean isFill) throws JSONException {
        String target = args.optString("target", "").trim();
        if (target.isEmpty()) return BridgeJson.err("target (ref like e1 or CSS selector) is required.");
        String js = isFill ? BrowserScripts.buildFillJs(target, args.optString("value", ""), args.optBoolean("submit", false))
                : BrowserScripts.buildClickJs(target);
        return parseJsJson(c.evalJsSync(tabId, js, 8000L));
    }

    private JSONObject handleEval(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        String script = args.optString("script", "").trim();
        if (script.isEmpty()) return BridgeJson.err("script is required.");
        String out = c.evalJsSync(tabId, script, BridgePolicy.clampLong(args.optLong("timeout_ms", 10000L), 1000L, 30000L));
        BrowserTabSession t = c.resolveTab(tabId, true);
        return out == null ? BridgeJson.err("JavaScript evaluation timed out or tab not found.")
                : BridgeJson.ok().put("result", out).put("tab_id", t != null ? t.id : "").put("url", t != null ? t.url : "");
    }

    private JSONObject handleScreenshot(InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        File out = BridgeOutputFileResolver.resolve(appCtx, args.optString("output_path", ""),
                "browser_" + System.currentTimeMillis() + ".png");
        String err = c.captureScreenshot(tabId, out);
        BrowserTabSession t = c.resolveTab(tabId, true);
        return err != null ? BridgeJson.err(err) : BridgeJson.ok().put("path", out.getAbsolutePath())
                .put("size_bytes", out.length()).put("tab_id", t != null ? t.id : "")
                .put("url", t != null ? t.url : "").put("title", t != null ? t.title : "");
    }

    private static JSONObject parseJsJson(String raw) throws JSONException {
        if (raw == null) return BridgeJson.err("Browser script timed out or tab not found.");
        if (raw.isEmpty()) return BridgeJson.err("Empty response from page (open a URL first).");
        try { return new JSONObject(raw); } catch (JSONException e) { return BridgeJson.ok().put("raw", raw); }
    }
}
