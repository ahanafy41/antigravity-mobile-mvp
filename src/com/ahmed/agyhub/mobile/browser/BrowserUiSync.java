package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.os.Looper;
import android.webkit.WebView;
import com.ahmed.agyhub.mobile.core.BrowserJsCodec;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Synchronous UI-thread execution helpers for WebView operations. */
final class BrowserUiSync {

    interface UiSupplier<T> { T get(); }

    private BrowserUiSync() {}

    static void runSync(Activity activity, Runnable task, long timeoutMs) {
        if (Looper.myLooper() == Looper.getMainLooper()) { task.run(); return; }
        CountDownLatch latch = new CountDownLatch(1);
        activity.runOnUiThread(() -> { try { task.run(); } finally { latch.countDown(); } });
        try { latch.await(timeoutMs, TimeUnit.MILLISECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    static <T> T callSync(Activity activity, UiSupplier<T> fn, long timeoutMs) {
        AtomicReference<T> ref = new AtomicReference<>();
        runSync(activity, () -> ref.set(fn.get()), timeoutMs);
        return ref.get();
    }

    static String evalJsSync(Activity activity, WebView webView, String js, long timeoutMs) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> res = new AtomicReference<>("");
        activity.runOnUiThread(() -> webView.evaluateJavascript(js,
                v -> { res.set(BrowserJsCodec.unquoteEvalResult(v)); latch.countDown(); }));
        try { return latch.await(timeoutMs, TimeUnit.MILLISECONDS) ? res.get() : null; }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return null; }
    }

    static boolean navigateAndWait(Activity activity, BrowserTabSession tab, String safeUrl,
                                   long waitMs, Boolean desktopOpt, Runnable syncUi) {
        CountDownLatch latch = new CountDownLatch(1);
        tab.loadLatch = latch; tab.lastError = ""; tab.loading = true;
        activity.runOnUiThread(() -> {
            if (desktopOpt != null) tab.setDesktopModeOnUi(desktopOpt);
            syncUi.run();
            tab.webView.loadUrl(safeUrl);
        });
        try { return latch.await(waitMs, TimeUnit.MILLISECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
    }

    static void applyNavAction(Activity activity, BrowserTabSession tab, String action, Runnable syncUi) {
        activity.runOnUiThread(() -> {
            if ("back".equals(action) && tab.webView.canGoBack()) tab.webView.goBack();
            else if ("forward".equals(action) && tab.webView.canGoForward()) tab.webView.goForward();
            else if ("reload".equals(action)) tab.webView.reload();
            else if ("clear".equals(action)) { tab.clearOnUi(); syncUi.run(); }
        });
    }
}
