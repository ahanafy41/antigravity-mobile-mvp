package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.LinuxEnv;

public final class SettingsSummaryUpdater {

    private SettingsSummaryUpdater() {
    }

    public static void update(Activity activity, TextView summaryText) {
        boolean debianReady = LinuxEnv.isInstalled(activity);
        String mode = HubService.isRunning()
                ? (HubService.runningInDebian ? "Debian لينكس" : "الوضع الأساسي")
                : "قيد التشغيل";
        String bridge = (HubService.activeBridge != null && HubService.activeBridge.getPort() > 0)
                ? "شغال (23 أداة MCP، منفذ " + HubService.activeBridge.getPort() + ")"
                : "غير متصل";
        String ver = AppVersionInfo.formatSummaryLine(activity);
        if (debianReady) {
            summaryText.setText(ver + "\nالبيئة: " + mode + " | الجسر: " + bridge);
            new Thread(() -> {
                long mb = LinuxEnv.getDiskUsageMb(LinuxEnv.getRootfsDir(activity));
                activity.runOnUiThread(() -> summaryText.setText(
                        ver + "\nالبيئة: " + mode + " (" + mb + " ميجا) | الجسر: " + bridge));
            }).start();
        } else {
            summaryText.setText(ver + "\nالبيئة: Debian غير مثبتة | الخادم: " + mode);
        }
    }
}
