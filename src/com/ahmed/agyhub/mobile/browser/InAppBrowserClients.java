package com.ahmed.agyhub.mobile.browser;

import android.graphics.Bitmap;
import android.net.http.SslError;
import android.os.Message;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import com.ahmed.agyhub.mobile.core.BrowserUrlPolicy;

/** Attaches hardened WebViewClient and WebChromeClient callbacks to the built-in browser. */
final class InAppBrowserClients {

    interface Hooks {
        void onStart(String url);
        void onFinish(String url, String title);
        void onError(String message);
        void onTitle(String title);
        void onSslError(SslErrorHandler handler, SslError error);
        boolean onCreateWindow(Message resultMsg);
        void onCloseWindow();
    }

    private InAppBrowserClients() {}

    static void attach(WebView webView, Hooks hooks) {
        webView.setWebViewClient(buildWebViewClient(hooks));
        webView.setWebChromeClient(buildWebChromeClient(hooks));
    }

    private static WebViewClient buildWebViewClient(Hooks hooks) {
        return new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                String u = req != null && req.getUrl() != null ? req.getUrl().toString() : "";
                return BrowserUrlPolicy.normalizeHttpUrl(u) == null;
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap fav) {
                hooks.onStart(url != null ? url : "");
            }
            @Override public void onPageFinished(WebView v, String url) {
                hooks.onFinish(url != null ? url : "", v.getTitle() != null ? v.getTitle() : "");
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (req == null || !req.isForMainFrame()) return;
                String msg = err != null && err.getDescription() != null ? err.getDescription().toString() : "Load error";
                hooks.onError(msg);
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError err) {
                hooks.onSslError(h, err);
            }
        };
    }

    private static WebChromeClient buildWebChromeClient(Hooks hooks) {
        return new WebChromeClient() {
            @Override public void onReceivedTitle(WebView v, String t) {
                if (t != null) hooks.onTitle(t);
            }
            @Override public boolean onCreateWindow(WebView v, boolean isDlg, boolean isUser, Message msg) {
                return hooks.onCreateWindow(msg);
            }
            @Override public void onCloseWindow(WebView window) {
                hooks.onCloseWindow();
            }
        };
    }
}
