package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.net.http.SslError;
import android.os.Message;
import android.view.ViewGroup;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import com.ahmed.agyhub.mobile.core.BrowserPopupPolicy;

/** Manages OAuth/GSI popup windows via WebViewTransport with a 48dp accessible close bar. */
final class BrowserPopupManager {
    private static final int CLOSE_BUTTON_DP = 48;
    private final Activity activity;
    private Dialog activeDialog;
    private WebView activePopup;
    private int depth = 0;

    BrowserPopupManager(Activity activity) { this.activity = activity; }

    boolean openPopup(Message resultMsg) {
        if (!canAttachTransport(resultMsg)) return false;
        dismissPopup();
        WebView popup = BrowserWebViewFactory.create(activity).webView;
        attachPopupClients(popup);
        Dialog dialog = buildPopupDialog(popup);
        activePopup = popup;
        activeDialog = dialog;
        depth = 1;
        ((WebView.WebViewTransport) resultMsg.obj).setWebView(popup);
        resultMsg.sendToTarget();
        dialog.show();
        return true;
    }

    void dismissPopup() {
        Dialog dialog = activeDialog;
        WebView popup = activePopup;
        activeDialog = null;
        activePopup = null;
        depth = 0;
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        if (popup != null) {
            popup.stopLoading();
            popup.destroy();
        }
    }

    private boolean canAttachTransport(Message resultMsg) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return false;
        if (!BrowserPopupPolicy.canOpenPopup(depth)) return false;
        return resultMsg != null && resultMsg.obj instanceof WebView.WebViewTransport;
    }

    private void attachPopupClients(WebView popup) {
        popup.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                String url = req != null && req.getUrl() != null ? req.getUrl().toString() : "";
                return !BrowserPopupPolicy.isAllowedPopupUrl(url);
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                BrowserLanSslHelper.handleSslError(activity, h, e);
            }
        });
        popup.setWebChromeClient(new WebChromeClient() {
            @Override public void onCloseWindow(WebView window) {
                dismissPopup();
            }
        });
    }

    private Dialog buildPopupDialog(WebView popup) {
        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_Light_NoActionBar_Fullscreen);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        Button closeBtn = new Button(activity);
        closeBtn.setText("إغلاق نافذة تسجيل الدخول");
        int minHeightPx = Math.round(CLOSE_BUTTON_DP * activity.getResources().getDisplayMetrics().density);
        closeBtn.setMinimumHeight(minHeightPx);
        closeBtn.setOnClickListener(v -> dismissPopup());
        root.addView(closeBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, minHeightPx));
        root.addView(popup, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        dialog.setContentView(root);
        dialog.setOnCancelListener(d -> dismissPopup());
        return dialog;
    }
}
