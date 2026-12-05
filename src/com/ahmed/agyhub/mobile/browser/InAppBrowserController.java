package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.view.View;
import android.webkit.CookieManager;
import com.ahmed.agyhub.mobile.core.BrowserJsCodec;
import com.ahmed.agyhub.mobile.core.BrowserUrlPolicy;
import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Thread-safe controller for the built-in Android WebView browser tab. */
public final class InAppBrowserController {

    private final Activity activity;
    private final InAppBrowserView ui;
    private volatile String currentUrl = "", currentTitle = "", lastError = "";
    private volatile boolean loading = false;
    private volatile CountDownLatch loadLatch;

    public InAppBrowserController(Activity activity) {
        this.activity = activity;
        this.ui = new InAppBrowserView(activity, this::goBack, this::goForward, this::reload, this::loadFromBar);
        InAppBrowserClients.attach(ui.webView, new InAppBrowserClients.Hooks() {
            @Override public void onStart(String url) {
                loading = true; lastError = ""; currentUrl = url;
                ui.urlInput.setText(currentUrl); ui.statusText.setText("جاري التحميل: " + currentUrl);
            }
            @Override public void onFinish(String url, String title) {
                loading = false; if (!url.isEmpty()) currentUrl = url; currentTitle = title;
                ui.urlInput.setText(currentUrl);
                ui.statusText.setText(title.isEmpty() ? "تم تحميل الصفحة" : "تم التحميل: " + title);
                CountDownLatch l = loadLatch; if (l != null) l.countDown();
            }
            @Override public void onError(String msg) {
                lastError = msg; ui.statusText.setText("خطأ في التحميل: " + msg);
                CountDownLatch l = loadLatch; if (l != null) l.countDown();
            }
            @Override public void onTitle(String title) { currentTitle = title; }
        });
    }

    public View getView() { return ui.root; }
    public String getCurrentUrl() { return currentUrl; }
    public String getCurrentTitle() { return currentTitle; }
    public String getLastError() { return lastError; }
    public boolean isLoading() { return loading; }
    public boolean canGoBack() { return ui.webView.canGoBack(); }
    public void goBack() { activity.runOnUiThread(() -> { if (ui.webView.canGoBack()) ui.webView.goBack(); }); }
    public void goForward() { activity.runOnUiThread(() -> { if (ui.webView.canGoForward()) ui.webView.goForward(); }); }
    public void reload() { activity.runOnUiThread(ui.webView::reload); }

    public void clearSession() {
        activity.runOnUiThread(() -> {
            ui.webView.stopLoading(); ui.webView.clearCache(true); ui.webView.clearHistory();
            CookieManager.getInstance().removeAllCookies(null);
            ui.webView.loadUrl("about:blank"); currentUrl = ""; currentTitle = ""; lastError = "";
            ui.urlInput.setText(""); ui.statusText.setText("تم مسح جلسة المتصفح الداخلي.");
        });
    }

    public boolean navigateAndWait(String safeUrl, long waitMs, boolean desktopMode) {
        CountDownLatch latch = new CountDownLatch(1); loadLatch = latch; lastError = ""; loading = true;
        activity.runOnUiThread(() -> { ui.setDesktopMode(desktopMode); ui.webView.loadUrl(safeUrl); });
        try { return latch.await(waitMs, TimeUnit.MILLISECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
    }

    public String evalJsSync(String js, long timeoutMs) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> res = new AtomicReference<>("");
        activity.runOnUiThread(() -> ui.webView.evaluateJavascript(js,
                v -> { res.set(BrowserJsCodec.unquoteEvalResult(v)); latch.countDown(); }));
        try { return latch.await(timeoutMs, TimeUnit.MILLISECONDS) ? res.get() : null; }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return null; }
    }

    public String captureScreenshot(File outFile) { return BrowserScreenshotHelper.capturePng(activity, ui.webView, outFile); }
    public void destroy() { BrowserRegistry.unregister(this); ui.webView.destroy(); }

    private void loadFromBar() {
        String safe = BrowserUrlPolicy.normalizeHttpUrl(ui.urlInput.getText().toString());
        if (safe == null) { ui.statusText.setText("الرابط غير صالح. استخدم رابط http أو https."); return; }
        ui.webView.loadUrl(safe);
    }
}
