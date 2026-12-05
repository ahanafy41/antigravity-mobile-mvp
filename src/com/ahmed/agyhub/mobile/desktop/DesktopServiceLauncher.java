package com.ahmed.agyhub.mobile.desktop;

import android.app.Service;
import com.ahmed.agyhub.mobile.service.HubOutputMonitor;
import com.ahmed.agyhub.mobile.service.HubReadinessPoller;
import java.io.IOException;

/**
 * Launches the Official Google Desktop Engine inside HubService while keeping
 * HubService isolated and under the 100-line limit.
 */
public final class DesktopServiceLauncher {

    public static final class Started {
        public final Process proc;
        public final Thread logThread;
        public final Thread pollThread;
        public Started(Process proc, Thread logThread, Thread pollThread) {
            this.proc = proc;
            this.logThread = logThread;
            this.pollThread = pollThread;
        }
    }

    private DesktopServiceLauncher() {}

    public static boolean shouldLaunchDesktop(Service svc, boolean useDebian) {
        return useDebian
                && DesktopEnginePrefs.isDesktopMode(svc)
                && DesktopEnginePrefs.isDesktopInstalled(svc)
                && (DesktopEnginePrefs.deviceSupportsDotprod() || DesktopEnginePrefs.hasQemuAarch64(svc));
    }

    public static Started start(Service svc, int port, HubReadinessPoller.StopFlag stopFlag) throws IOException {
        String csrf = DesktopProcessFactory.generateCsrfToken();
        Process proc = DesktopProcessFactory.createBuilder(svc, port, csrf).start();
        try { proc.getOutputStream().close(); } catch (IOException ignored) {}
        HubOutputMonitor monitor = new HubOutputMonitor();
        Thread logThread = monitor.start(svc, proc, port, true);
        Thread pollThread = DesktopReadinessPoller.start(svc, proc, port, csrf, monitor, stopFlag);
        return new Started(proc, logThread, pollThread);
    }
}
