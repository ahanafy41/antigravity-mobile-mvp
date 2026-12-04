package com.ahmed.agyhub.mobile.ui;

import android.content.Context;
import android.webkit.WebView;

import com.ahmed.agyhub.mobile.bridge.BridgePrefs;

/**
 * Injects the isolated Arabic RTL localization script (assets/web_i18n_ar.js)
 * into local Antigravity WebView pages when enabled.
 */
public final class WebI18nInjector {

    public static final String PREF_KEY = "web_arabic_i18n";
    private static volatile String cachedScript;

    private WebI18nInjector() {
    }

    public static boolean isEnabled(Context ctx) {
        return BridgePrefs.isEnabled(ctx, PREF_KEY);
    }

    public static boolean toggle(Context ctx) {
        boolean next = !isEnabled(ctx);
        BridgePrefs.setEnabled(ctx, PREF_KEY, next);
        return next;
    }

    public static String statusLabel(Context ctx) {
        return "تعريب واجهة الويب (RTL): " + (isEnabled(ctx) ? "مفعّل" : "معطّل");
    }

    public static void injectIfEnabled(WebView view) {
        if (view == null) return;
        Context ctx = view.getContext();
        if (!isEnabled(ctx)) return;
        String script = cachedScript;
        if (script == null) {
            script = MainJsPatcher.readAssetText(ctx, "web_i18n_ar.js");
            cachedScript = script;
        }
        if (script != null && !script.isEmpty()) {
            view.evaluateJavascript(script, null);
        }
    }
}
