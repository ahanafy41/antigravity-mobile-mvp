package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.desktop.HubDesktopModeHelper;

public final class HubWebController {
    public interface Host { void onRestartHubRequested(); void onRequestMicPermissionForWeb(); }
    private final Activity activity;
    private final View rootView;
    private final TextView hubStatusText;
    private final android.webkit.WebView webView;
    private final HubWebChromeClient chromeClient;
    private final String defaultMobileUa;
    private String loadedUrl = null;

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    public HubWebController(Activity activity, Host host) {
        this.activity = activity;
        String a11yScript = MainJsPatcher.readAssetText(activity, "a11y_fix.js");
        LinearLayout pane = new LinearLayout(activity);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutParams(new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL); bar.setGravity(Gravity.CENTER_VERTICAL); bar.setBackgroundColor(UiTheme.PANEL_BG);
        bar.setPadding(UiTheme.dp(activity, 8), UiTheme.dp(activity, 4), UiTheme.dp(activity, 8), UiTheme.dp(activity, 4));
        hubStatusText = new TextView(activity);
        hubStatusText.setText("جارٍ تشغيل الخادم..."); hubStatusText.setTextColor(UiTheme.TEXT);
        hubStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13); hubStatusText.setMaxLines(2); hubStatusText.setEllipsize(TextUtils.TruncateAt.END);
        hubStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        hubStatusText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(hubStatusText);
        Button reloadBtn = UiTheme.makeCompactButton(activity, "تحديث", "تحديث الصفحة", UiTheme.BTN);
        bar.addView(reloadBtn); pane.addView(bar);

        webView = new android.webkit.WebView(activity);
        reloadBtn.setOnClickListener(v -> {
            if (loadedUrl != null) { webView.reload(); updateStatus("جارٍ تحديث الصفحة..."); }
            else if (com.ahmed.agyhub.mobile.HubService.isRunning() && com.ahmed.agyhub.mobile.HubService.activeUrl != null)
                loadHubIfNeeded(com.ahmed.agyhub.mobile.HubService.activeUrl, com.ahmed.agyhub.mobile.HubService.runningInDebian);
            else { host.onRestartHubRequested(); updateStatus("جارٍ إعادة تشغيل الخادم..."); }
        });
        webView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        webView.setBackgroundColor(UiTheme.BG);
        WebSettings s = webView.getSettings();
        defaultMobileUa = s.getUserAgentString();
        HubDesktopModeHelper.applyToWebView(webView, defaultMobileUa, HubDesktopModeHelper.isEnabled(activity));
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setDatabaseEnabled(true);
        s.setSupportMultipleWindows(true); s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        HubWebViewClient.Callbacks cbs = new HubWebViewClient.Callbacks() {
            @Override public void onOpenExternal(String url) { openInCustomTab(url); }
            @Override public void onStatus(String text) { updateStatus(text); }
        };
        chromeClient = new HubWebChromeClient(activity, webView, host, cbs);
        webView.setWebViewClient(new HubWebViewClient(a11yScript, cbs));
        webView.setWebChromeClient(chromeClient);
        pane.addView(webView);
        this.rootView = pane;
    }

    public View getView() { return rootView; }
    public void resetLoadedUrl() { loadedUrl = null; }
    public void updateStatus(String text) { activity.runOnUiThread(() -> hubStatusText.setText(text)); }
    public void applyDesktopWebMode(boolean enabled) {
        activity.runOnUiThread(() -> {
            HubDesktopModeHelper.applyToWebView(webView, defaultMobileUa, enabled);
            if (loadedUrl != null) { updateStatus("جارٍ إعادة تحميل الصفحة..."); webView.reload(); }
        });
    }
    public void onMicPermissionResult(boolean granted) { chromeClient.onMicPermissionResult(granted); }
    public boolean canGoBack() { return webView != null && webView.canGoBack(); }
    public void goBack() { if (webView != null) webView.goBack(); }
    public void destroy() { if (webView != null) webView.destroy(); }
    public void openInCustomTab(String url) { CustomTabHelper.open(activity, url, this::updateStatus); }
    public void loadHubIfNeeded(String hubUrl, boolean linuxMode) {
        if (hubUrl == null || (hubUrl.equals(loadedUrl) && webView.getUrl() != null)) return;
        loadedUrl = hubUrl;
        updateStatus(linuxMode ? "تم الاتصال (لينكس + الجسر)" : "تم الاتصال (الوضع الأساسي)");
        webView.loadUrl(hubUrl);
    }
}
