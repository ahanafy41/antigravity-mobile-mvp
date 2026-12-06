package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.webkit.CookieManager;
import android.webkit.WebView;
import com.ahmed.agyhub.mobile.core.BrowserTabPolicy;
import java.util.concurrent.CountDownLatch;

/** Holds state and isolated WebView instance for a single browser tab. */
public final class BrowserTabSession {

    interface Events {
        void onTabUpdated(BrowserTabSession tab, String statusMessage);
    }

    public final String id;
    public final String owner;
    public final WebView webView;
    private final String mobileUa;
    public volatile String url = "";
    public volatile String title = "";
    public volatile String lastError = "";
    public volatile boolean loading = false;
    public volatile boolean desktopMode = false;
    volatile CountDownLatch loadLatch;

    BrowserTabSession(Activity activity, String id, String owner, boolean desktopMode, Events events) {
        this.id = id;
        this.owner = owner;
        BrowserWebViewFactory.ConfiguredWebView created = BrowserWebViewFactory.create(activity);
        this.webView = created.webView;
        this.mobileUa = created.mobileUa;
        setDesktopModeOnUi(desktopMode);
        InAppBrowserClients.attach(webView, new InAppBrowserClients.Hooks() {
            @Override public void onStart(String u) {
                loading = true; lastError = ""; url = u;
                events.onTabUpdated(BrowserTabSession.this, "جارٍ التحميل: " + url);
            }
            @Override public void onFinish(String u, String t) {
                loading = false; if (!u.isEmpty()) url = u; title = t;
                if (BrowserTabSession.this.desktopMode) applyViewportScriptOnUi();
                events.onTabUpdated(BrowserTabSession.this,
                        title.isEmpty() ? "تم تحميل الصفحة" : "تم التحميل: " + title);
                CountDownLatch l = loadLatch; if (l != null) l.countDown();
            }
            @Override public void onError(String msg) {
                lastError = msg;
                events.onTabUpdated(BrowserTabSession.this, "خطأ في التحميل: " + msg);
                CountDownLatch l = loadLatch; if (l != null) l.countDown();
            }
            @Override public void onTitle(String t) {
                title = t;
                events.onTabUpdated(BrowserTabSession.this, null);
            }
        });
    }

    void setDesktopModeOnUi(boolean desktop) {
        this.desktopMode = desktop;
        BrowserWebViewFactory.applyDesktopMode(webView, mobileUa, desktop);
    }

    void applyViewportScriptOnUi() {
        webView.evaluateJavascript(BrowserTabPolicy.buildDesktopViewportScript(desktopMode), null);
    }

    void clearOnUi() {
        webView.stopLoading();
        webView.clearCache(true);
        webView.clearHistory();
        CookieManager.getInstance().removeAllCookies(null);
        webView.loadUrl("about:blank");
        url = ""; title = ""; lastError = ""; loading = false;
    }

    void destroyOnUi() {
        webView.stopLoading();
        webView.destroy();
    }
}
