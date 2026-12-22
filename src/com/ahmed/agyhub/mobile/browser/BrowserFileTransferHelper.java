package com.ahmed.agyhub.mobile.browser;

import android.webkit.WebView;

/** Tracks WebView download requests in tab diagnostics so file transfers never fail silently. */
final class BrowserFileTransferHelper {

    private BrowserFileTransferHelper() {}

    static void attachDownloadListener(WebView webView, BrowserDiagnosticsBuffer diagnostics) {
        if (webView == null || diagnostics == null) return;
        webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            String safeUrl = url != null ? url : "";
            String mime = mimetype != null ? mimetype : "application/octet-stream";
            diagnostics.addConsole("DOWNLOAD",
                    "Download requested: " + safeUrl + " (" + mime + ", " + contentLength + " bytes)", 0);
        });
    }
}
