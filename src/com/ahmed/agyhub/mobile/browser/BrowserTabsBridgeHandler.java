package com.ahmed.agyhub.mobile.browser;

import android.content.Context;
import com.ahmed.agyhub.mobile.bridge.BridgeJson;
import com.ahmed.agyhub.mobile.core.BridgePolicy;
import com.ahmed.agyhub.mobile.core.BrowserTabPolicy;
import com.ahmed.agyhub.mobile.core.BrowserUrlPolicy;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Handles android_browser_tabs and android_browser_nav MCP actions. */
final class BrowserTabsBridgeHandler {

    private BrowserTabsBridgeHandler() {}

    static JSONObject handleTabs(Context ctx, InAppBrowserController c, JSONObject args) throws JSONException {
        String action = args.optString("action", "list").trim();
        String tabId = args.optString("tab_id", "").trim();
        switch (action) {
            case "list": return buildTabsList(c, "list");
            case "new": return handleNew(ctx, c, args);
            case "switch": {
                if (!BrowserTabPolicy.isValidTabId(tabId)) return BridgeJson.err("Valid tab_id is required.");
                BrowserTabSession s = c.switchTabSync(tabId);
                return s == null ? BridgeJson.err("Tab not found: " + tabId)
                        : buildTabsList(c, "switch").put("tab_id", s.id);
            }
            case "close": {
                if (!BrowserTabPolicy.isValidTabId(tabId)) return BridgeJson.err("Valid tab_id is required.");
                return c.closeTabSync(tabId) ? buildTabsList(c, "close").put("closed_tab_id", tabId)
                        : BridgeJson.err("Tab not found: " + tabId);
            }
            case "desktop": {
                boolean desktop = args.optBoolean("desktop_mode", true);
                BrowserTabSession s = c.setDesktopModeSync(tabId, desktop, true);
                return s == null ? BridgeJson.err("Tab not found: " + tabId)
                        : buildTabsList(c, "desktop").put("tab_id", s.id).put("desktop_mode", s.desktopMode);
            }
            default: return BridgeJson.err("Invalid tabs action: " + action);
        }
    }

    static JSONObject handleNav(Context ctx, InAppBrowserController c, JSONObject args, String tabId) throws JSONException {
        String action = args.optString("action", "status").trim();
        BrowserTabSession t;
        boolean shown = false;
        if ("desktop_on".equals(action) || "desktop_off".equals(action)) {
            t = c.setDesktopModeSync(tabId, "desktop_on".equals(action), true);
        } else if ("show".equals(action)) {
            t = c.resolveTab(tabId, true);
            shown = BrowserPrefs.isAutoShowAgentTab(ctx);
            if (shown && t != null) { c.switchTabSync(t.id); BrowserRegistry.requestShowTab(); }
        } else if ("back".equals(action) || "forward".equals(action) || "reload".equals(action)
                || "clear".equals(action) || "status".equals(action)) {
            t = c.navAction(tabId, action);
        } else return BridgeJson.err("Invalid action: " + action);
        return t == null ? BridgeJson.err("Tab not found: " + tabId)
                : BridgeJson.ok().put("action", action).put("tab_id", t.id).put("shown", shown)
                        .put("desktop_mode", t.desktopMode).put("url", t.url)
                        .put("title", t.title).put("loading", t.loading);
    }

    private static JSONObject handleNew(Context ctx, InAppBrowserController c, JSONObject args) throws JSONException {
        boolean desktop = args.optBoolean("desktop_mode", false);
        boolean activate = BrowserPrefs.isAutoShowAgentTab(ctx);
        BrowserTabSession tab = c.createTabSync("agent", desktop, activate);
        if (tab == null) return BridgeJson.err("Max tabs limit reached (" + BrowserTabPolicy.MAX_TABS + ").");
        if (activate) BrowserRegistry.requestShowTab();
        String rawUrl = args.optString("url", "").trim();
        boolean loaded = false;
        if (!rawUrl.isEmpty()) {
            String safeUrl = BrowserUrlPolicy.normalizeHttpUrl(rawUrl);
            if (safeUrl == null) return BridgeJson.err("Invalid or disallowed URL (only http/https supported).");
            long waitMs = BridgePolicy.clampLong(args.optLong("wait_ms", 15000L), 1000L, 45000L);
            loaded = c.navigateAndWait(tab, safeUrl, waitMs, desktop);
        }
        return buildTabsList(c, "new").put("tab_id", tab.id).put("desktop_mode", tab.desktopMode)
                .put("shown", activate).put("url", tab.url).put("title", tab.title).put("loaded", loaded);
    }

    static JSONObject buildTabsList(InAppBrowserController c, String action) throws JSONException {
        List<BrowserTabSession> tabs = c.listTabs();
        String activeId = c.getActiveTabId();
        JSONArray arr = new JSONArray();
        for (BrowserTabSession t : tabs) {
            arr.put(new JSONObject().put("tab_id", t.id).put("owner", t.owner).put("url", t.url)
                    .put("title", t.title).put("desktop_mode", t.desktopMode)
                    .put("loading", t.loading).put("active", t.id.equals(activeId)));
        }
        return BridgeJson.ok().put("action", action).put("active_tab_id", activeId)
                .put("tab_count", tabs.size()).put("tabs", arr);
    }
}
