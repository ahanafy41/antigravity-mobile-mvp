package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.http.SslError;
import android.webkit.SslErrorHandler;
import com.ahmed.agyhub.mobile.core.BrowserLocalNetworkPolicy;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Handles WebView SSL errors securely: public sites are always rejected,
 * while private LAN/router hosts prompt for explicit per-session user consent.
 */
final class BrowserLanSslHelper {

    private static final Set<String> APPROVED_LAN_HOSTS =
            Collections.synchronizedSet(new HashSet<>());

    private BrowserLanSslHelper() {}

    static void handleSslError(Activity activity, SslErrorHandler handler, SslError error) {
        if (handler == null) return;
        String url = error != null ? error.getUrl() : "";
        if (!BrowserLocalNetworkPolicy.isPrivateLanUrl(url)) {
            handler.cancel();
            return;
        }
        String host = BrowserLocalNetworkPolicy.extractNormalizedHost(url);
        if (APPROVED_LAN_HOSTS.contains(host)) {
            handler.proceed();
            return;
        }
        promptForLanConsent(activity, host, handler);
    }

    private static void promptForLanConsent(Activity activity, String host, SslErrorHandler handler) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            handler.cancel();
            return;
        }
        activity.runOnUiThread(() -> showConsentDialog(activity, host, handler));
    }

    private static void showConsentDialog(Activity activity, String host, SslErrorHandler handler) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            handler.cancel();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle("شهادة أمان للراوتر المحلي")
                .setMessage("الصفحة المحلية (" + host + ") تستخدم شهادة أمان غير موثقة. هل تريد المتابعة؟")
                .setCancelable(false)
                .setPositiveButton("متابعة", (d, w) -> {
                    APPROVED_LAN_HOSTS.add(host);
                    handler.proceed();
                })
                .setNegativeButton("إلغاء", (d, w) -> handler.cancel())
                .show();
    }
}
