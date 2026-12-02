package com.ahmed.agyhub.mobile.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Controller for Tab 0 (Antigravity Hub WebView):
 * patches /main.js word-span animation, injects a11y_fix.js, grants WebRTC mic, and routes OAuth to Custom Tabs.
 */
public final class HubWebController {

    public interface Host {
        void onRestartHubRequested();
        void onRequestMicPermissionForWeb();
    }

    private static final String MAIN_JS_OLD = "if(!c&&d.current.size===0)return f.current=a;";
    private static final String MAIN_JS_NEW = "return a;";

    private final Activity activity;
    private final Host host;
    private final String a11yScript;
    private final View rootView;
    private final TextView hubStatusText;
    private final WebView webView;

    private String loadedUrl = null;
    private PermissionRequest pendingWebPermissionRequest = null;
    private volatile String cachedMainJsUrl = null;
    private volatile byte[] cachedMainJsBytes = null;

    @SuppressLint("SetJavaScriptEnabled")
    public HubWebController(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        this.a11yScript = readAssetText("a11y_fix.js");

        LinearLayout pane = new LinearLayout(activity);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout statusBar = new LinearLayout(activity);
        statusBar.setOrientation(LinearLayout.HORIZONTAL);
        statusBar.setGravity(Gravity.CENTER_VERTICAL);
        statusBar.setBackgroundColor(UiTheme.PANEL_BG);
        statusBar.setPadding(UiTheme.dp(activity, 8), UiTheme.dp(activity, 4),
                UiTheme.dp(activity, 8), UiTheme.dp(activity, 4));

        hubStatusText = new TextView(activity);
        hubStatusText.setText("جاري تشغيل خادم أنتي جرافيتي...");
        hubStatusText.setTextColor(UiTheme.TEXT);
        hubStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hubStatusText.setMaxLines(2);
        hubStatusText.setEllipsize(TextUtils.TruncateAt.END);
        hubStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        hubStatusText.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statusBar.addView(hubStatusText);

        Button reloadBtn = UiTheme.makeCompactButton(activity, "تحديث", "تحديث صفحة أنتي جرافيتي", UiTheme.BTN);
        statusBar.addView(reloadBtn);
        pane.addView(statusBar);

        webView = new WebView(activity);
        reloadBtn.setOnClickListener(v -> {
            if (loadedUrl != null) {
                webView.reload();
                updateStatus("جاري تحديث الصفحة...");
            } else if (HubService.isRunning() && HubService.activeUrl != null) {
                loadHubIfNeeded(HubService.activeUrl, HubService.runningInDebian);
            } else {
                host.onRestartHubRequested();
                updateStatus("جاري إعادة تشغيل الخادم...");
            }
        });
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        webView.setBackgroundColor(UiTheme.BG);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new HubWebViewClient());
        webView.setWebChromeClient(new HubWebChromeClient());

        pane.addView(webView);
        this.rootView = pane;
    }

    public View getView() {
        return rootView;
    }

    public void resetLoadedUrl() {
        loadedUrl = null;
    }

    public void loadHubIfNeeded(String hubUrl, boolean linuxMode) {
        if (hubUrl == null) return;
        if (hubUrl.equals(loadedUrl) && webView.getUrl() != null) return;
        loadedUrl = hubUrl;
        updateStatus(linuxMode
                ? "تم الاتصال بالخادم (Debian لينكس + جسر أندرويد)، جاري التحميل..."
                : "تم الاتصال بالخادم (الوضع الأساسي)، جاري التحميل...");
        webView.loadUrl(hubUrl);
    }

    public void updateStatus(String text) {
        activity.runOnUiThread(() -> hubStatusText.setText(text));
    }

    public void onMicPermissionResult(boolean granted) {
        if (pendingWebPermissionRequest != null) {
            PermissionRequest req = pendingWebPermissionRequest;
            pendingWebPermissionRequest = null;
            if (granted) req.grant(req.getResources());
            else req.deny();
        }
    }

    public boolean canGoBack() {
        return webView != null && webView.canGoBack();
    }

    public void goBack() {
        if (webView != null) webView.goBack();
    }

    public void destroy() {
        if (webView != null) webView.destroy();
    }

    public void openInCustomTab(String url) {
        activity.runOnUiThread(() -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            Bundle extras = new Bundle();
            extras.putBinder("android.support.customtabs.extra.SESSION", null);
            extras.putInt("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF0F172A);
            intent.putExtras(extras);
            intent.setPackage("com.android.chrome");
            try {
                activity.startActivity(intent);
            } catch (ActivityNotFoundException e) {
                intent.setPackage(null);
                try {
                    activity.startActivity(intent);
                } catch (ActivityNotFoundException ignored) {
                    updateStatus("لا يوجد متصفح متاح لفتح رابط تسجيل الدخول");
                    return;
                }
            }
            updateStatus("تم فتح تسجيل الدخول في كروم");
        });
    }

    private boolean isExternalUrl(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return false;
        String h = uri.getHost();
        return h != null && !BridgePolicy.isLocalHost(h);
    }

    private String readAssetText(String name) {
        try (InputStream is = activity.getAssets().open(name);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private class HubWebViewClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (request == null || !"GET".equalsIgnoreCase(request.getMethod())) return null;
            Uri uri = request.getUrl();
            if (uri == null || !BridgePolicy.isLocalHost(uri.getHost()) || !"/main.js".equals(uri.getPath())) {
                return null;
            }
            String urlStr = uri.toString();
            byte[] patched = cachedMainJsBytes;
            if (patched == null || !urlStr.equals(cachedMainJsUrl)) {
                patched = fetchAndPatchMainJs(urlStr);
                if (patched == null) return null;
                cachedMainJsUrl = urlStr;
                cachedMainJsBytes = patched;
            }
            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-cache");
            return new WebResourceResponse("text/javascript", "utf-8", 200, "OK",
                    headers, new ByteArrayInputStream(patched));
        }

        private byte[] fetchAndPatchMainJs(String urlStr) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept-Encoding", "identity");
                if (conn.getResponseCode() != 200) return null;
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                    String body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    return body.replace(MAIN_JS_OLD, MAIN_JS_NEW).getBytes(StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                return null;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (isExternalUrl(uri)) {
                openInCustomTab(uri.toString());
                return true;
            }
            return false;
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            if (url != null && (url.startsWith("http://127.0.0.1:") || url.startsWith("http://localhost:"))) {
                if (a11yScript != null && !a11yScript.isEmpty()) {
                    view.evaluateJavascript(a11yScript, null);
                }
                updateStatus(HubService.runningInDebian
                        ? "أنتي جرافيتي جاهز (Debian لينكس + جسر أندرويد)"
                        : "أنتي جرافيتي جاهز (الوضع الأساسي)");
            }
        }
    }

    private class HubWebChromeClient extends WebChromeClient {
        @Override
        public void onPermissionRequest(PermissionRequest request) {
            activity.runOnUiThread(() -> {
                Uri origin = request.getOrigin();
                if (origin == null || !BridgePolicy.isLocalHost(origin.getHost())) {
                    request.deny();
                    return;
                }
                boolean wantsAudio = false;
                for (String res : request.getResources()) {
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)) {
                        wantsAudio = true;
                        break;
                    }
                }
                if (!wantsAudio) {
                    request.deny();
                    return;
                }
                if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED) {
                    request.grant(request.getResources());
                } else {
                    if (pendingWebPermissionRequest != null) pendingWebPermissionRequest.deny();
                    pendingWebPermissionRequest = request;
                    host.onRequestMicPermissionForWeb();
                }
            });
        }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
            WebView tempWebView = new WebView(activity);
            tempWebView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                    Uri uri = request.getUrl();
                    if (uri != null) {
                        if (isExternalUrl(uri)) openInCustomTab(uri.toString());
                        else webView.loadUrl(uri.toString());
                    }
                    v.destroy();
                    return true;
                }
            });
            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(tempWebView);
            resultMsg.sendToTarget();
            return true;
        }
    }
}
