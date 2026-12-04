package com.ahmed.agyhub.mobile.ui;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Message;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

public final class HubWebChromeClient extends WebChromeClient {

    private final Activity activity;
    private final WebView mainWebView;
    private final HubWebController.Host host;
    private final HubWebViewClient.Callbacks callbacks;
    private PermissionRequest pendingRequest = null;

    public HubWebChromeClient(Activity activity, WebView mainWebView,
                              HubWebController.Host host, HubWebViewClient.Callbacks callbacks) {
        this.activity = activity;
        this.mainWebView = mainWebView;
        this.host = host;
        this.callbacks = callbacks;
    }

    public void onMicPermissionResult(boolean granted) {
        if (pendingRequest != null) {
            PermissionRequest req = pendingRequest;
            pendingRequest = null;
            if (granted) req.grant(req.getResources()); else req.deny();
        }
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        activity.runOnUiThread(() -> {
            Uri origin = request.getOrigin();
            if (origin == null || !BridgePolicy.isLocalHost(origin.getHost())) { request.deny(); return; }
            boolean wantsAudio = false;
            for (String res : request.getResources()) {
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)) { wantsAudio = true; break; }
            }
            if (!wantsAudio) { request.deny(); return; }
            if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                request.grant(request.getResources());
            } else {
                if (pendingRequest != null) pendingRequest.deny();
                pendingRequest = request;
                host.onRequestMicPermissionForWeb();
            }
        });
    }

    @Override
    public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
        WebView temp = new WebView(activity);
        temp.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri uri = req.getUrl();
                if (uri != null) {
                    if (HubWebViewClient.isExternalUrl(uri)) callbacks.onOpenExternal(uri.toString());
                    else mainWebView.loadUrl(uri.toString());
                }
                v.destroy();
                return true;
            }
        });
        ((WebView.WebViewTransport) resultMsg.obj).setWebView(temp);
        resultMsg.sendToTarget();
        return true;
    }
}
