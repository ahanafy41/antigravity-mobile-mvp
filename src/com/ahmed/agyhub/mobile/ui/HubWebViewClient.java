package com.ahmed.agyhub.mobile.ui;

import android.net.Uri;
import android.net.http.SslError;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

public final class HubWebViewClient extends WebViewClient {

    public interface Callbacks {
        void onOpenExternal(String url);
        void onStatus(String text);
    }

    private final MainJsPatcher patcher = new MainJsPatcher();
    private final String a11yScript;
    private final Callbacks callbacks;

    public HubWebViewClient(String a11yScript, Callbacks callbacks) {
        this.a11yScript = a11yScript;
        this.callbacks = callbacks;
    }

    public static boolean isExternalUrl(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return false;
        String h = uri.getHost();
        return h != null && !BridgePolicy.isLocalHost(h);
    }

    @Override
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        return patcher.maybeIntercept(request);
    }

    @Override
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        Uri uri = request.getUrl();
        if (isExternalUrl(uri)) {
            callbacks.onOpenExternal(uri.toString());
            return true;
        }
        return false;
    }

    @Override
    public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
        String u = error != null ? error.getUrl() : null;
        String host = u != null ? Uri.parse(u).getHost() : null;
        if (host != null && BridgePolicy.isLocalHost(host)) handler.proceed();
        else handler.cancel();
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        if (url != null && (url.startsWith("http://127.0.0.1:") || url.startsWith("http://localhost:")
                || url.startsWith("https://127.0.0.1:") || url.startsWith("https://localhost:"))) {
            if (a11yScript != null && !a11yScript.isEmpty()) view.evaluateJavascript(a11yScript, null);
            WebI18nInjector.injectIfEnabled(view);
            callbacks.onStatus(HubService.runningInDebian
                    ? "أنتي جرافيتي جاهز (Debian لينكس + جسر أندرويد)"
                    : "أنتي جرافيتي جاهز (الوضع الأساسي)");
        }
    }
}
