package com.ahmed.agyhub.mobile.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import com.ahmed.agyhub.mobile.HubService;

public final class HubBroadcastReceiver extends BroadcastReceiver {

    private final HubWebController hub;
    private final SettingsController settings;
    private volatile String lastAuthUrl = null;

    public HubBroadcastReceiver(HubWebController hub, SettingsController settings) {
        this.hub = hub;
        this.settings = settings;
    }

    public void register(Context ctx) {
        IntentFilter filter = new IntentFilter();
        filter.addAction(HubService.ACTION_HUB_READY);
        filter.addAction(HubService.ACTION_HUB_ERROR);
        filter.addAction(HubService.ACTION_AUTH_URL);
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(this, filter, Context.RECEIVER_NOT_EXPORTED);
        else ctx.registerReceiver(this, filter);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        if (HubService.ACTION_HUB_READY.equals(action)) {
            String url = intent.getStringExtra(HubService.EXTRA_URL);
            int port = intent.getIntExtra(HubService.EXTRA_PORT, -1);
            boolean linuxMode = intent.getBooleanExtra(HubService.EXTRA_LINUX_MODE, false);
            if (url == null && port > 0) url = "http://127.0.0.1:" + port + "/";
            if (url != null) hub.loadHubIfNeeded(url, linuxMode);
            settings.refreshState();
        } else if (HubService.ACTION_HUB_ERROR.equals(action)) {
            String msg = intent.getStringExtra(HubService.EXTRA_MESSAGE);
            hub.updateStatus("خطأ: " + (msg != null ? msg : "تعذر تشغيل الخادم"));
            settings.refreshState();
        } else if (HubService.ACTION_AUTH_URL.equals(action)) {
            String url = intent.getStringExtra(HubService.EXTRA_URL);
            if (url != null && !url.equals(lastAuthUrl)) {
                lastAuthUrl = url;
                hub.openInCustomTab(url);
            }
        }
    }
}
