package com.ahmed.agyhub.mobile.desktop;

import android.app.Service;
import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.core.DesktopReleaseParser;
import com.ahmed.agyhub.mobile.service.HubBroadcasts;
import com.ahmed.agyhub.mobile.service.HubNotificationHelper;
import com.ahmed.agyhub.mobile.service.HubOutputMonitor;
import com.ahmed.agyhub.mobile.service.HubProcessFactory;
import com.ahmed.agyhub.mobile.service.HubReadinessPoller;

/**
 * Waits for Desktop language_server to open its HTTPS port, mints a UI bootstrap token
 * via POST /auth/mint, and notifies the WebView when ready.
 */
public final class DesktopReadinessPoller {

    private DesktopReadinessPoller() {}

    public static Thread start(Service svc, Process proc, int fallbackPort, String csrf,
                               HubOutputMonitor monitor, HubReadinessPoller.StopFlag stopFlag) {
        Thread t = new Thread(() -> poll(svc, proc, fallbackPort, csrf, monitor, stopFlag), "agy-desktop-poll");
        t.start();
        return t;
    }

    private static void poll(Service svc, Process proc, int fallbackPort, String csrf,
                             HubOutputMonitor monitor, HubReadinessPoller.StopFlag stopFlag) {
        for (int attempt = 0; attempt < 150 && !stopFlag.isStopping(); attempt++) {
            if (HubService.isRunning()) return;
            if (!HubProcessFactory.isAlive(proc)) {
                String tail = monitor.getTail();
                HubBroadcasts.sendError(svc, "توقف محرك سطح المكتب قبل البدء" + (tail.isEmpty() ? "" : ": " + tail));
                svc.stopSelf();
                return;
            }
            DesktopReleaseParser.PortMatch pm = monitor.getDetectedDesktopPort();
            int port = pm != null ? pm.port : fallbackPort;
            boolean https = pm == null || pm.https;
            String token = DesktopAuthMinter.mintBootstrapTokenOnce(port, https, csrf);
            if (token != null && !token.isEmpty()) {
                String scheme = https ? "https" : "http";
                String url = scheme + "://127.0.0.1:" + port + "/#t=" + token;
                HubService.activePort = port;
                HubService.activeUrl = url;
                HubService.running = true;
                HubNotificationHelper.updateNotification(svc, HubNotificationHelper.buildStatusSummary());
                HubBroadcasts.sendReady(svc, port, url, true);
                return;
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            }
        }
        if (!stopFlag.isStopping() && !HubService.isRunning()) {
            String tail = monitor.getTail();
            HubBroadcasts.sendError(svc, "انتهت مهلة بدء محرك سطح المكتب" + (tail.isEmpty() ? "" : " | " + tail));
            svc.stopSelf();
        }
    }
}
