package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.ahmed.agyhub.mobile.ui.UiTheme;

/** Accessible RTL multi-tab UI container for the built-in Chromium WebView browser. */
public final class InAppBrowserView {

    public final LinearLayout root;
    final InAppBrowserToolbar toolbar;
    final BrowserTabBarView tabBar;
    public final EditText urlInput;
    public final TextView statusText;
    final FrameLayout webContainer;

    public InAppBrowserView(Activity a, Runnable onBack, Runnable onForward,
                            Runnable onReload, Runnable onToggleDesktop, Runnable onGo,
                            BrowserTabBarView.Listener tabListener) {
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiTheme.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        toolbar = new InAppBrowserToolbar(a, onBack, onForward, onReload, onToggleDesktop, onGo);
        urlInput = toolbar.urlInput;
        root.addView(toolbar.view);

        tabBar = new BrowserTabBarView(a, tabListener);
        root.addView(tabBar.view);

        statusText = new TextView(a);
        statusText.setTextColor(UiTheme.MUTED);
        statusText.setBackgroundColor(UiTheme.BG);
        statusText.setTextSize(12);
        statusText.setPadding(UiTheme.dp(a, 10), UiTheme.dp(a, 4), UiTheme.dp(a, 10), UiTheme.dp(a, 4));
        statusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        statusText.setText("المتصفح الداخلي جاهز. اكتب رابطاً أو افتح تبويباً جديداً.");
        root.addView(statusText);

        webContainer = new FrameLayout(a);
        webContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(webContainer);
    }

    void attachWebView(WebView webView) {
        webView.setVisibility(View.INVISIBLE);
        webView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        webContainer.addView(webView);
    }

    void removeWebView(WebView webView) {
        webContainer.removeView(webView);
    }

    void showOnlyWebView(WebView active) {
        for (int i = 0; i < webContainer.getChildCount(); i++) {
            View child = webContainer.getChildAt(i);
            boolean isActive = child == active;
            child.setVisibility(isActive ? View.VISIBLE : View.INVISIBLE);
            child.setImportantForAccessibility(isActive
                    ? View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        if (active != null) active.bringToFront();
    }
}
