package com.ahmed.agyhub.mobile;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_NOTIF_PERM = 1001;
    private static final String MAIN_JS_OLD = "if(!c&&d.current.size===0)return f.current=a;";
    private static final String MAIN_JS_NEW = "return a;";

    private TextView statusText;
    private WebView webView;
    private String a11yScript;
    private String loadedUrl = null;

    private volatile String cachedMainJsUrl = null;
    private volatile byte[] cachedMainJsBytes = null;
    private volatile String lastOpenedAuthUrl = null;

    private final BroadcastReceiver hubReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();
            if (HubService.ACTION_HUB_READY.equals(action)) {
                String url = intent.getStringExtra(HubService.EXTRA_URL);
                int port = intent.getIntExtra(HubService.EXTRA_PORT, -1);
                if (url == null && port > 0) {
                    url = "http://127.0.0.1:" + port + "/";
                }
                if (url != null) {
                    loadHubIfNeeded(url);
                }
            } else if (HubService.ACTION_HUB_ERROR.equals(action)) {
                String msg = intent.getStringExtra(HubService.EXTRA_MESSAGE);
                updateStatus("خطأ: " + (msg != null ? msg : "تعذر تشغيل الخادم"));
            } else if (HubService.ACTION_AUTH_URL.equals(action)) {
                String url = intent.getStringExtra(HubService.EXTRA_URL);
                if (url != null && !url.equals(lastOpenedAuthUrl)) {
                    lastOpenedAuthUrl = url;
                    openInCustomTab(url);
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        a11yScript = readAssetText("a11y_fix.js");
        buildUi();
        requestNotificationPermissionIfNeeded();
        registerHubReceiver();
        startHubService();

        if (HubService.isRunning() && HubService.activeUrl != null) {
            loadHubIfNeeded(HubService.activeUrl);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        int pad6 = dp(6);
        int minTouch = dp(48);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#1E293B"));
        topBar.setPadding(pad6, pad6, pad6, pad6);
        topBar.setMinimumHeight(dp(52));

        statusText = new TextView(this);
        statusText.setText("جاري تشغيل خادم أنتي جرافيتي...");
        statusText.setTextColor(Color.parseColor("#F8FAFC"));
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusText.setMaxLines(2);
        statusText.setEllipsize(TextUtils.TruncateAt.END);
        statusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        statusLp.setMarginEnd(dp(6));
        statusText.setLayoutParams(statusLp);
        topBar.addView(statusText);

        Button reloadBtn = makeBarButton("تحديث", "تحديث الصفحة", minTouch, "#334155");
        reloadBtn.setOnClickListener(v -> {
            if (loadedUrl != null) {
                webView.reload();
                updateStatus("جاري تحديث الصفحة...");
            } else if (HubService.isRunning() && HubService.activeUrl != null) {
                loadHubIfNeeded(HubService.activeUrl);
            } else {
                startHubService();
                updateStatus("جاري إعادة تشغيل الخادم...");
            }
        });
        topBar.addView(reloadBtn);

        Button batteryBtn = makeBarButton("البطارية", "استثناء من توفير البطارية", minTouch, "#334155");
        batteryBtn.setOnClickListener(v -> openBatteryOptimizationSettings());
        topBar.addView(batteryBtn);

        Button stopBtn = makeBarButton("إيقاف", "إيقاف الخادم وإغلاق التطبيق", minTouch, "#991B1B");
        stopBtn.setOnClickListener(v -> {
            stopService(new Intent(this, HubService.class));
            finish();
        });
        topBar.addView(stopBtn);

        root.addView(topBar);

        webView = new WebView(this);
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        webView.setBackgroundColor(Color.parseColor("#0F172A"));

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

        root.addView(webView);
        setContentView(root);
    }

    private Button makeBarButton(String label, String contentDesc, int minTouch, String bgHex) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setContentDescription(contentDesc);
        btn.setTextColor(Color.WHITE);
        btn.setBackgroundColor(Color.parseColor(bgHex));
        btn.setAllCaps(false);
        btn.setMinWidth(minTouch);
        btn.setMinHeight(minTouch);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        int padH = dp(10);
        btn.setPadding(padH, dp(4), padH, dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMarginStart(dp(4));
        btn.setLayoutParams(lp);
        return btn;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
        ));
    }

    private void startHubService() {
        Intent serviceIntent = new Intent(this, HubService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }

    private void registerHubReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(HubService.ACTION_HUB_READY);
        filter.addAction(HubService.ACTION_HUB_ERROR);
        filter.addAction(HubService.ACTION_AUTH_URL);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(hubReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(hubReceiver, filter);
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        REQ_NOTIF_PERM
                );
            }
        }
    }

    private void loadHubIfNeeded(String hubUrl) {
        if (hubUrl == null) return;
        if (hubUrl.equals(loadedUrl) && webView.getUrl() != null) {
            return;
        }
        loadedUrl = hubUrl;
        updateStatus("تم الاتصال بالخادم، جاري تحميل الواجهة...");
        webView.loadUrl(hubUrl);
    }

    private void updateStatus(String text) {
        runOnUiThread(() -> {
            if (statusText != null) {
                statusText.setText(text);
            }
        });
    }

    private boolean isLocalHost(String host) {
        return "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host);
    }

    private boolean isExternalUrl(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            return false;
        }
        String host = uri.getHost();
        if (host == null) return false;
        return !isLocalHost(host);
    }

    private void openInCustomTab(String url) {
        runOnUiThread(() -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            Bundle extras = new Bundle();
            extras.putBinder("android.support.customtabs.extra.SESSION", null);
            extras.putInt("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF0F172A);
            intent.putExtras(extras);
            intent.setPackage("com.android.chrome");
            try {
                startActivity(intent);
            } catch (ActivityNotFoundException e) {
                intent.setPackage(null);
                try {
                    startActivity(intent);
                } catch (ActivityNotFoundException ignored) {
                    updateStatus("لا يوجد متصفح متاح لفتح رابط تسجيل الدخول");
                    return;
                }
            }
            updateStatus("تم فتح تسجيل الدخول في كروم");
        });
    }

    private void openBatteryOptimizationSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (ActivityNotFoundException ignored) {
                updateStatus("تعذر فتح إعدادات البطارية");
            }
        }
    }

    private String readAssetText(String name) {
        try (InputStream is = getAssets().open(name);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private class HubWebViewClient extends WebViewClient {

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (request == null || !"GET".equalsIgnoreCase(request.getMethod())) {
                return null;
            }
            Uri uri = request.getUrl();
            if (uri == null || !isLocalHost(uri.getHost()) || !"/main.js".equals(uri.getPath())) {
                return null;
            }

            String urlStr = uri.toString();
            byte[] patched = cachedMainJsBytes;
            if (patched == null || !urlStr.equals(cachedMainJsUrl)) {
                patched = fetchAndPatchMainJs(urlStr);
                if (patched == null) {
                    return null;
                }
                cachedMainJsUrl = urlStr;
                cachedMainJsBytes = patched;
            }

            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-cache");
            return new WebResourceResponse(
                    "text/javascript",
                    "utf-8",
                    200,
                    "OK",
                    headers,
                    new ByteArrayInputStream(patched)
            );
        }

        private byte[] fetchAndPatchMainJs(String urlStr) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept-Encoding", "identity");
                if (conn.getResponseCode() != 200) {
                    return null;
                }
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                    }
                    String body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    String updated = body.replace(MAIN_JS_OLD, MAIN_JS_NEW);
                    return updated.getBytes(StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                return null;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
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
                updateStatus("أنتي جرافيتي جاهز");
            }
        }
    }

    private class HubWebChromeClient extends WebChromeClient {
        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
            WebView tempWebView = new WebView(MainActivity.this);
            tempWebView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                    Uri uri = request.getUrl();
                    if (uri != null) {
                        if (isExternalUrl(uri)) {
                            openInCustomTab(uri.toString());
                        } else {
                            webView.loadUrl(uri.toString());
                        }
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

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            moveTaskToBack(true);
        }
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(hubReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
