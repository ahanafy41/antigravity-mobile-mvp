package com.ahmed.agyhub.mobile.browser;

import android.content.Context;
import com.ahmed.agyhub.mobile.bridge.BridgeJson;
import com.ahmed.agyhub.mobile.bridge.BridgeOutputFileResolver;
import com.ahmed.agyhub.mobile.core.BridgePolicy;
import com.ahmed.agyhub.mobile.core.BrowserUrlPolicy;
import java.io.File;
import org.json.JSONException;
import org.json.JSONObject;

/** MCP tool handlers for the built-in Android WebView browser (zero external Chrome). */
public final class BrowserBridgeTools {

    private final Context appCtx;

    public BrowserBridgeTools(Context ctx) { this.appCtx = ctx.getApplicationContext(); }

    public JSONObject invoke(String name, JSONObject args) throws JSONException {
        InAppBrowserController c = BrowserRegistry.getController();
        if (c == null) return BridgeJson.err("Built-in browser is unavailable (open Antigravity app first).");
        switch (name) {
            case "android_browser_open": return handleOpen(c, args);
            case "android_browser_snapshot": return parseJsJson(c.evalJsSync(BrowserScripts.buildSnapshotJs(
                    BridgePolicy.clampInt(args.optInt("max_elements", 80), 10, 250),
                    BridgePolicy.clampInt(args.optInt("max_text", 8000), 500, 30000)), 10000L));
            case "android_browser_click": return runTargetJs(c, args, false);
            case "android_browser_fill": return runTargetJs(c, args, true);
            case "android_browser_scroll": return parseJsJson(c.evalJsSync(BrowserScripts.buildScrollJs(
                    args.optString("direction", "down").trim(),
                    BridgePolicy.clampInt(args.optInt("amount", 600), 50, 5000)), 5000L));
            case "android_browser_eval": return handleEval(c, args);
            case "android_browser_screenshot": return handleScreenshot(c, args);
            case "android_browser_nav": return handleNav(c, args);
            default: return BridgeJson.err("Unknown browser tool: " + name);
        }
    }

    private JSONObject handleOpen(InAppBrowserController c, JSONObject args) throws JSONException {
        String safeUrl = BrowserUrlPolicy.normalizeHttpUrl(args.optString("url", ""));
        if (safeUrl == null) return BridgeJson.err("Invalid or disallowed URL (only http/https supported).");
        long waitMs = BridgePolicy.clampLong(args.optLong("wait_ms", 15000L), 1000L, 45000L);
        if (args.optBoolean("show_tab", false)) BrowserRegistry.requestShowTab();
        boolean done = c.navigateAndWait(safeUrl, waitMs, args.optBoolean("desktop_mode", false));
        return BridgeJson.ok().put("url", c.getCurrentUrl()).put("title", c.getCurrentTitle())
                .put("loaded", done).put("loading", c.isLoading()).put("error", c.getLastError());
    }

    private JSONObject runTargetJs(InAppBrowserController c, JSONObject args, boolean isFill) throws JSONException {
        String target = args.optString("target", "").trim();
        if (target.isEmpty()) return BridgeJson.err("target (ref like e1 or CSS selector) is required.");
        String js = isFill ? BrowserScripts.buildFillJs(target, args.optString("value", ""), args.optBoolean("submit", false))
                : BrowserScripts.buildClickJs(target);
        return parseJsJson(c.evalJsSync(js, 8000L));
    }

    private JSONObject handleEval(InAppBrowserController c, JSONObject args) throws JSONException {
        String script = args.optString("script", "").trim();
        if (script.isEmpty()) return BridgeJson.err("script is required.");
        String out = c.evalJsSync(script, BridgePolicy.clampLong(args.optLong("timeout_ms", 10000L), 1000L, 30000L));
        return out == null ? BridgeJson.err("JavaScript evaluation timed out.")
                : BridgeJson.ok().put("result", out).put("url", c.getCurrentUrl());
    }

    private JSONObject handleScreenshot(InAppBrowserController c, JSONObject args) throws JSONException {
        File out = BridgeOutputFileResolver.resolve(appCtx, args.optString("output_path", ""),
                "browser_" + System.currentTimeMillis() + ".png");
        String err = c.captureScreenshot(out);
        return err != null ? BridgeJson.err(err)
                : BridgeJson.ok().put("path", out.getAbsolutePath()).put("size_bytes", out.length())
                        .put("url", c.getCurrentUrl()).put("title", c.getCurrentTitle());
    }

    private JSONObject handleNav(InAppBrowserController c, JSONObject args) throws JSONException {
        String action = args.optString("action", "status").trim();
        if ("back".equals(action)) c.goBack();
        else if ("forward".equals(action)) c.goForward();
        else if ("reload".equals(action)) c.reload();
        else if ("clear".equals(action)) c.clearSession();
        else if ("show".equals(action)) BrowserRegistry.requestShowTab();
        else if (!"status".equals(action)) return BridgeJson.err("Invalid action: " + action);
        return BridgeJson.ok().put("action", action).put("url", c.getCurrentUrl())
                .put("title", c.getCurrentTitle()).put("loading", c.isLoading());
    }

    private static JSONObject parseJsJson(String raw) throws JSONException {
        if (raw == null) return BridgeJson.err("Browser script timed out.");
        if (raw.isEmpty()) return BridgeJson.err("Empty response from page (open a URL first).");
        try { return new JSONObject(raw); } catch (JSONException e) { return BridgeJson.ok().put("raw", raw); }
    }
}
