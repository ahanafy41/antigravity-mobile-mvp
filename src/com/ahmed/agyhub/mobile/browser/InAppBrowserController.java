package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.view.View;
import com.ahmed.agyhub.mobile.core.BrowserTabPolicy;
import com.ahmed.agyhub.mobile.core.BrowserUrlPolicy;
import java.io.File;
import java.util.List;

/** Thread-safe multi-tab controller for the built-in Android WebView browser. */
public final class InAppBrowserController {

    private final Activity activity;
    private final InAppBrowserView ui;
    private final BrowserTabStore store = new BrowserTabStore();
    private final BrowserTabSession.Events tabEvents = this::handleTabUpdated;

    public InAppBrowserController(Activity activity) {
        this.activity = activity;
        this.ui = new InAppBrowserView(activity, this::goBack, this::goForward, this::reload,
                this::toggleActiveDesktop, this::loadFromBar, new BrowserTabBarView.Listener() {
                    @Override public void onNewTab() { onUserNewTab(); }
                    @Override public void onSelectTab(String id) { store.switchOnUi(id, ui); }
                    @Override public void onCloseTab(String id) { store.closeOnUi(id, activity, tabEvents, ui); }
                });
        store.createOnUi(activity, "user", false, true, tabEvents, ui);
    }

    public View getView() { return ui.root; }
    public List<BrowserTabSession> listTabs() { return store.snapshotList(); }
    public String getActiveTabId() { return store.getActiveTabId(); }
    public boolean hasAgentTab() { return store.hasAgentTab(); }
    public BrowserTabSession resolveTab(String tabId, boolean forAgent) { return store.resolve(tabId, forAgent); }
    public boolean canGoBack() { BrowserTabSession t = store.getActiveTab(); return t != null && t.webView.canGoBack(); }
    public void goBack() { BrowserTabSession t = store.getActiveTab(); if (t != null) navAction(t.id, "back"); }
    public void goForward() { BrowserTabSession t = store.getActiveTab(); if (t != null) navAction(t.id, "forward"); }
    public void reload() { BrowserTabSession t = store.getActiveTab(); if (t != null) navAction(t.id, "reload"); }

    public BrowserTabSession createTabSync(String owner, boolean desktop, boolean activate) {
        return BrowserUiSync.callSync(activity, () -> store.createOnUi(activity, owner, desktop, activate, tabEvents, ui), 5000L);
    }
    public BrowserTabSession switchTabSync(String tabId) { return BrowserUiSync.callSync(activity, () -> store.switchOnUi(tabId, ui), 5000L); }
    public boolean closeTabSync(String tabId) { return Boolean.TRUE.equals(BrowserUiSync.callSync(activity, () -> store.closeOnUi(tabId, activity, tabEvents, ui), 5000L)); }

    public BrowserTabSession setDesktopModeSync(String tabId, boolean desktop, boolean reloadIfLoaded) {
        BrowserTabSession t = store.resolve(tabId, true);
        if (t == null) return null;
        BrowserUiSync.runSync(activity, () -> {
            t.setDesktopModeOnUi(desktop);
            if (reloadIfLoaded && !t.url.isEmpty() && !"about:blank".equals(t.url)) t.webView.reload();
            else t.applyViewportScriptOnUi();
            store.syncUiToActive(ui);
            if (t.id.equals(store.getActiveTabId())) {
                ui.statusText.setText(desktop ? "تم تفعيل وضع سطح المكتب." : "تم التبديل إلى وضع الموبايل.");
            }
        }, 5000L);
        return t;
    }

    public boolean navigateAndWait(BrowserTabSession tab, String safeUrl, long waitMs, Boolean desktopOpt) {
        return BrowserUiSync.navigateAndWait(activity, tab, safeUrl, waitMs, desktopOpt, () -> store.syncUiToActive(ui));
    }
    public String evalJsSync(String tabId, String js, long timeoutMs) {
        BrowserTabSession t = store.resolve(tabId, true); return t == null ? null : BrowserUiSync.evalJsSync(activity, t.webView, js, timeoutMs);
    }
    public String captureScreenshot(String tabId, File outFile) {
        BrowserTabSession t = store.resolve(tabId, true); return t == null ? "Tab not found" : BrowserScreenshotHelper.capturePng(activity, t.webView, outFile);
    }
    public BrowserTabSession navAction(String tabId, String action) {
        BrowserTabSession t = store.resolve(tabId, true); if (t != null) BrowserUiSync.applyNavAction(activity, t, action, () -> store.syncUiToActive(ui)); return t;
    }

    public void destroy() { BrowserRegistry.unregister(this); BrowserUiSync.runSync(activity, () -> store.destroyAllOnUi(ui), 3000L); }
    private void onUserNewTab() {
        BrowserTabSession s = store.createOnUi(activity, "user", false, true, tabEvents, ui);
        ui.statusText.setText(s != null ? "تم فتح تبويب جديد." : "وصلت للحد الأقصى للتبويبات (" + BrowserTabPolicy.MAX_TABS + ").");
    }
    private void toggleActiveDesktop() { BrowserTabSession t = store.getActiveTab(); if (t != null) setDesktopModeSync(t.id, !t.desktopMode, true); }
    private void loadFromBar() {
        BrowserTabSession t = store.getActiveTab();
        if (t == null) return;
        String safe = BrowserUrlPolicy.normalizeHttpUrl(ui.urlInput.getText().toString());
        if (safe == null) { ui.statusText.setText("الرابط غير صالح. استخدم رابط http أو https."); return; }
        t.webView.loadUrl(safe);
    }
    private void handleTabUpdated(BrowserTabSession tab, String msg) {
        if (tab.id.equals(store.getActiveTabId())) {
            if (!tab.url.isEmpty()) ui.urlInput.setText(tab.url);
            if (msg != null) ui.statusText.setText(msg);
            ui.toolbar.setDesktopActive(tab.desktopMode);
        }
        ui.tabBar.render(store.snapshotList(), store.getActiveTabId());
    }
}
