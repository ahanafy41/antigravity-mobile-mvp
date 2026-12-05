package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import com.ahmed.agyhub.mobile.core.BrowserTabPolicy;
import java.util.ArrayList;
import java.util.List;

/** Thread-safe store managing multiple WebView tab sessions and agent-tab isolation. */
final class BrowserTabStore {

    private final List<BrowserTabSession> tabs = new ArrayList<>();
    private String activeTabId = "", agentTabId = "";
    private int counter = 0;

    synchronized List<BrowserTabSession> snapshotList() { return new ArrayList<>(tabs); }
    synchronized String getActiveTabId() { return activeTabId; }
    synchronized boolean hasAgentTab() { return findById(agentTabId) != null; }
    synchronized int size() { return tabs.size(); }

    synchronized BrowserTabSession findById(String id) {
        if (id == null || id.isEmpty()) return null;
        for (BrowserTabSession t : tabs) if (t.id.equals(id)) return t;
        return null;
    }

    synchronized BrowserTabSession getActiveTab() { BrowserTabSession a = findById(activeTabId); return a != null ? a : (tabs.isEmpty() ? null : tabs.get(0)); }

    synchronized BrowserTabSession resolve(String requestedId, boolean forAgent) {
        if (requestedId != null && !requestedId.trim().isEmpty()) return findById(requestedId.trim());
        if (forAgent && !agentTabId.isEmpty()) {
            BrowserTabSession agentTab = findById(agentTabId);
            if (agentTab != null) return agentTab;
        }
        return getActiveTab();
    }

    BrowserTabSession createOnUi(Activity a, String owner, boolean desktop, boolean activate,
                                 BrowserTabSession.Events ev, InAppBrowserView ui) {
        String id;
        synchronized (this) {
            if (!BrowserTabPolicy.canOpenTab(tabs.size())) return null;
            id = BrowserTabPolicy.nextTabId(++counter);
        }
        BrowserTabSession s = new BrowserTabSession(a, id, owner, desktop, ev);
        ui.attachWebView(s.webView);
        synchronized (this) {
            tabs.add(s);
            if (BrowserTabPolicy.isAgentOwned(owner)) agentTabId = id;
            if (activate || activeTabId.isEmpty()) activeTabId = id;
        }
        syncUiToActive(ui);
        return s;
    }

    BrowserTabSession switchOnUi(String tabId, InAppBrowserView ui) {
        BrowserTabSession target;
        synchronized (this) { target = findById(tabId); if (target == null) return null; activeTabId = target.id; }
        syncUiToActive(ui); return target;
    }

    boolean closeOnUi(String tabId, Activity a, BrowserTabSession.Events ev, InAppBrowserView ui) {
        BrowserTabSession removed = null;
        int idx = -1;
        synchronized (this) {
            for (int i = 0; i < tabs.size(); i++) {
                if (tabs.get(i).id.equals(tabId)) { removed = tabs.remove(i); idx = i; break; }
            }
            if (removed == null) return false;
            if (tabId.equals(agentTabId)) agentTabId = "";
            if (tabId.equals(activeTabId)) {
                int fb = BrowserTabPolicy.pickFallbackIndex(idx, tabs.size());
                activeTabId = fb >= 0 ? tabs.get(fb).id : "";
            }
        }
        ui.removeWebView(removed.webView); removed.destroyOnUi();
        if (size() == 0) createOnUi(a, "user", false, true, ev, ui); else syncUiToActive(ui);
        return true;
    }

    void syncUiToActive(InAppBrowserView ui) {
        BrowserTabSession active = getActiveTab();
        if (active != null) {
            ui.showOnlyWebView(active.webView);
            ui.urlInput.setText(active.url);
            ui.toolbar.setDesktopActive(active.desktopMode);
        }
        ui.tabBar.render(snapshotList(), getActiveTabId());
    }

    void destroyAllOnUi(InAppBrowserView ui) {
        List<BrowserTabSession> copy;
        synchronized (this) { copy = new ArrayList<>(tabs); tabs.clear(); activeTabId = ""; agentTabId = ""; }
        for (BrowserTabSession t : copy) { ui.removeWebView(t.webView); t.destroyOnUi(); }
    }
}
