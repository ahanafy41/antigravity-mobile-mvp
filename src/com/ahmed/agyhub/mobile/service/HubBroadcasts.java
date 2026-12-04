package com.ahmed.agyhub.mobile.service;

import android.content.Context;
import android.content.Intent;

import com.ahmed.agyhub.mobile.HubService;

public final class HubBroadcasts {

    private HubBroadcasts() {
    }

    public static void sendReady(Context ctx, int port, String url, boolean linuxMode) {
        Intent i = new Intent(HubService.ACTION_HUB_READY);
        i.setPackage(ctx.getPackageName());
        i.putExtra(HubService.EXTRA_PORT, port);
        i.putExtra(HubService.EXTRA_URL, url);
        i.putExtra(HubService.EXTRA_LINUX_MODE, linuxMode);
        ctx.sendBroadcast(i);
    }

    public static void sendError(Context ctx, String msg) {
        Intent i = new Intent(HubService.ACTION_HUB_ERROR);
        i.setPackage(ctx.getPackageName());
        i.putExtra(HubService.EXTRA_MESSAGE, msg);
        ctx.sendBroadcast(i);
    }

    public static void sendAuthUrl(Context ctx, String url) {
        Intent i = new Intent(HubService.ACTION_AUTH_URL);
        i.setPackage(ctx.getPackageName());
        i.putExtra(HubService.EXTRA_URL, url);
        ctx.sendBroadcast(i);
    }
}
