package com.ahmed.agyhub.mobile.service;

import android.app.Service;

import com.ahmed.agyhub.mobile.HubService;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

public final class HubReadinessPoller {

    public interface StopFlag {
        boolean isStopping();
    }

    private HubReadinessPoller() {
    }

    public static Thread start(Service svc, Process proc, int port, boolean useDebian,
                               HubOutputMonitor monitor, StopFlag stopFlag) {
        Thread t = new Thread(() -> poll(svc, proc, port, useDebian, monitor, stopFlag), "agy-hub-poll");
        t.start();
        return t;
    }

    private static void poll(Service svc, Process proc, int port, boolean useDebian,
                             HubOutputMonitor monitor, StopFlag stopFlag) {
        String probeUrl = "http://127.0.0.1:" + port + "/";
        int httpOkTicks = 0;

        for (int attempt = 0; attempt < 150 && !stopFlag.isStopping(); attempt++) {
            if (HubService.isRunning()) return;
            if (!HubProcessFactory.isAlive(proc)) {
                String tail = monitor.getTail();
                HubBroadcasts.sendError(svc, "توقف الخادم قبل البدء" + (tail.isEmpty() ? "" : ": " + tail));
                svc.stopSelf();
                return;
            }
            if (probeOnce(probeUrl)) {
                httpOkTicks++;
                if (HubService.activeUrl != null) return;
                if (httpOkTicks >= 10) {
                    HubService.activePort = port;
                    HubService.activeUrl = probeUrl;
                    HubService.running = true;
                    HubNotificationHelper.updateNotification(svc, HubNotificationHelper.buildStatusSummary());
                    HubBroadcasts.sendReady(svc, port, probeUrl, useDebian);
                    return;
                }
            }
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                return;
            }
        }
        if (!stopFlag.isStopping() && !HubService.isRunning()) {
            String tail = monitor.getTail();
            HubBroadcasts.sendError(svc, "انتهت مهلة انتظار الخادم على المنفذ " + port + (tail.isEmpty() ? "" : " | " + tail));
            svc.stopSelf();
        }
    }

    private static boolean probeOnce(String probeUrl) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(probeUrl).openConnection();
            conn.setConnectTimeout(500);
            conn.setReadTimeout(500);
            conn.setRequestMethod("GET");
            int code = conn.getResponseCode();
            return code >= 200 && code < 400;
        } catch (IOException ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
