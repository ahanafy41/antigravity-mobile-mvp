package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.ahmed.agyhub.mobile.ui.UiTheme;

/** Accessible RTL UI container for the built-in Chromium WebView browser. */
public final class InAppBrowserView {

    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";

    public final LinearLayout root;
    public final EditText urlInput;
    public final TextView statusText;
    public final WebView webView;
    private final String mobileUa;

    public InAppBrowserView(Activity a, Runnable onBack, Runnable onForward,
                            Runnable onReload, Runnable onGo) {
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiTheme.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        InAppBrowserToolbar toolbar = new InAppBrowserToolbar(a, onBack, onForward, onReload, onGo);
        urlInput = toolbar.urlInput;
        root.addView(toolbar.view);

        statusText = new TextView(a);
        statusText.setTextColor(UiTheme.TEXT_MUTED);
        statusText.setBackgroundColor(UiTheme.BG);
        statusText.setTextSize(12);
        statusText.setPadding(UiTheme.dp(a, 10), UiTheme.dp(a, 4), UiTheme.dp(a, 10), UiTheme.dp(a, 4));
        statusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        statusText.setText("المتصفح الداخلي جاهز. اكتب رابطاً أو دَع الوكيل يفتحه تلقائياً.");
        root.addView(statusText);

        webView = new WebView(a);
        webView.setBackgroundColor(Color.WHITE);
        webView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true); ws.setDatabaseEnabled(true);
        ws.setAllowFileAccess(false); ws.setAllowContentAccess(false);
        ws.setLoadWithOverviewMode(true); ws.setUseWideViewPort(true);
        ws.setBuiltInZoomControls(true); ws.setDisplayZoomControls(false);
        mobileUa = ws.getUserAgentString().replace("; wv)", ")");
        ws.setUserAgentString(mobileUa);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        root.addView(webView);
    }

    public void setDesktopMode(boolean desktop) {
        webView.getSettings().setUserAgentString(desktop ? DESKTOP_UA : mobileUa);
    }
}
