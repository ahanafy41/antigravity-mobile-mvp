package com.ahmed.agyhub.mobile.desktop;

import android.app.Activity;
import android.content.Context;
import android.webkit.WebView;
import com.ahmed.agyhub.mobile.ui.SettingsController;
import com.ahmed.agyhub.mobile.ui.SettingsDialogs;

/**
 * Optional toggle that switches the Hub WebView User-Agent to Linux desktop so
 * the embedded Antigravity web UI enables desktop-gated features like Settings Search.
 */
public final class HubDesktopModeHelper {

    public static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";

    private static final String PREFS = "agy_desktop_engine_prefs";
    private static final String KEY_ENABLED = "hub_web_desktop_mode";

    private HubDesktopModeHelper() {}

    public static boolean isEnabled(Context ctx) {
        return ctx.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context ctx, boolean enabled) {
        ctx.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply();
    }

    public static void applyToWebView(WebView webView, String defaultMobileUa, boolean desktop) {
        if (webView == null) return;
        webView.getSettings().setUserAgentString(desktop ? DESKTOP_UA : defaultMobileUa);
    }

    public static String getButtonLabel(Context ctx) {
        return "وضع سطح المكتب للواجهة: " + (isEnabled(ctx) ? "مفعّل" : "معطّل");
    }

    public static String getToggleStatusMessage(boolean enabled) {
        return enabled
                ? "تم تفعيل وضع سطح المكتب للواجهة. جارٍ إعادة تحميل الصفحة..."
                : "تم إيقاف وضع سطح المكتب للواجهة. جارٍ إعادة تحميل الصفحة...";
    }

    public static void toggle(Activity a, SettingsController.Host host,
                              SettingsDialogs.StatusCallback statusCb, Runnable onRefresh) {
        boolean next = !isEnabled(a);
        setEnabled(a, next);
        host.onHubDesktopModeChanged(next);
        statusCb.onStatus(getToggleStatusMessage(next));
        onRefresh.run();
    }
}
