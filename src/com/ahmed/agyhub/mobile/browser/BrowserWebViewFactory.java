package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.graphics.Color;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;

/** Factory and desktop-mode configuration for hardened in-app WebView tabs. */
final class BrowserWebViewFactory {

    static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";

    static final class ConfiguredWebView {
        final WebView webView;
        final String mobileUa;

        ConfiguredWebView(WebView webView, String mobileUa) {
            this.webView = webView;
            this.mobileUa = mobileUa;
        }
    }

    private BrowserWebViewFactory() {}

    static ConfiguredWebView create(Activity a) {
        WebView w = new WebView(a);
        w.setBackgroundColor(Color.WHITE);
        w.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        WebSettings ws = w.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setSupportMultipleWindows(true);
        ws.setJavaScriptCanOpenWindowsAutomatically(true);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        String mobileUa = ws.getUserAgentString().replace("; wv)", ")");
        ws.setUserAgentString(mobileUa);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        return new ConfiguredWebView(w, mobileUa);
    }

    static void applyDesktopMode(WebView webView, String mobileUa, boolean desktop) {
        WebSettings ws = webView.getSettings();
        ws.setUserAgentString(desktop ? DESKTOP_UA : mobileUa);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
    }
}
