package com.ahmed.agyhub.mobile.desktop;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.TextView;
import com.ahmed.agyhub.mobile.ui.SettingsController;
import com.ahmed.agyhub.mobile.ui.SettingsDialogs;

/**
 * Accessible Arabic UI dialog for checking, updating, and switching between
 * CLI Hub and Official Google Desktop Engine.
 */
public final class DesktopEngineDialogs {

    private DesktopEngineDialogs() {}

    public static String getButtonLabel(Activity a) {
        boolean desk = DesktopEnginePrefs.isDesktopMode(a);
        String ver = DesktopEnginePrefs.getInstalledVersion(a);
        if (desk) return "محرك التشغيل: سطح المكتب (v" + (ver.isEmpty() ? "?" : ver) + ")";
        return "محرك التشغيل: CLI Hub (اضغط للتبديل لسطح المكتب)";
    }

    public static void show(Activity a, SettingsController.Host host,
                            SettingsDialogs.StatusCallback statusCb, TextView logText, Runnable onRefresh) {
        boolean installed = DesktopEnginePrefs.isDesktopInstalled(a);
        boolean isDesktop = DesktopEnginePrefs.isDesktopMode(a);
        String ver = DesktopEnginePrefs.getInstalledVersion(a);
        String cpuMode = DesktopEnginePrefs.deviceSupportsDotprod()
                ? "تشغيل أصلي مباشر (ARMv8.2+)"
                : "تشغيل أصلي فوري عبر libdotprod_compat (بدون qemu وبدون باتشات)";

        String info = "المحرك الحالي: " + (isDesktop ? "سطح المكتب (Desktop)" : "CLI Hub (الافتراضي)")
                + "\nإصدار سطح المكتب المثبّت: " + (installed ? "v" + ver : "غير مثبّت بعد")
                + "\nوضع المعالج على جهازك: " + cpuMode
                + "\nمصدر التحديث المستقل: antigravity.google/download";

        String[] actions = {
                "فحص هل يوجد تحديث جديد لسطح المكتب (بدون تحميل)",
                installed ? "تحديث محرك سطح المكتب الآن (يتحقق من الإصدار أولاً)" : "تثبيت محرك سطح المكتب من جوجل مباشرة",
                "التبديل إلى محرك سطح المكتب (Desktop + /swarm)",
                "التبديل إلى محرك CLI Hub (السريع الافتراضي)"
        };

        new AlertDialog.Builder(a)
                .setTitle("إدارة وتحديث محرك التشغيل")
                .setItems(actions, (d, which) -> {
                    if (which == 0) DesktopInstaller.checkLatestAsync(a, makeCb(a, host, statusCb, logText, onRefresh, false));
                    else if (which == 1) DesktopInstaller.installOrUpdateAsync(a, false, makeCb(a, host, statusCb, logText, onRefresh, true));
                    else if (which == 2) switchToDesktop(a, host, statusCb, logText, onRefresh);
                    else switchToCli(a, host, statusCb, onRefresh);
                })
                .setNeutralButton("الحالة", (d, w) -> new AlertDialog.Builder(a)
                        .setTitle("حالة المحرك المزدوج").setMessage(info).setPositiveButton("حسناً", null).show())
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private static DesktopInstaller.Callback makeCb(Activity a, SettingsController.Host host,
                                                    SettingsDialogs.StatusCallback statusCb, TextView logText,
                                                    Runnable onRefresh, boolean restartIfDesktop) {
        return new DesktopInstaller.Callback() {
            @Override public void onProgress(String msg) {
                statusCb.onStatus(msg); a.runOnUiThread(() -> logText.setText(msg));
            }
            @Override public void onComplete(boolean ok, String msg) {
                statusCb.onStatus(msg);
                a.runOnUiThread(() -> {
                    logText.setText(msg); onRefresh.run();
                    if (ok && restartIfDesktop && DesktopEnginePrefs.isDesktopMode(a)) host.onRestartHub(true);
                });
            }
        };
    }

    private static void switchToDesktop(Activity a, SettingsController.Host host,
                                        SettingsDialogs.StatusCallback statusCb, TextView logText, Runnable onRefresh) {
        if (!DesktopEnginePrefs.isDesktopInstalled(a)) {
            String msg = "محرك سطح المكتب غير مثبّت بعد. اختر (تثبيت محرك سطح المكتب) أولاً.";
            statusCb.onStatus(msg); a.runOnUiThread(() -> logText.setText(msg));
            return;
        }
        DesktopEnginePrefs.setEngineMode(a, DesktopEnginePrefs.MODE_DESKTOP);
        statusCb.onStatus("تم التبديل إلى محرك سطح المكتب. جاري إعادة التشغيل...");
        onRefresh.run(); host.onRestartHub(true);
    }

    private static void switchToCli(Activity a, SettingsController.Host host,
                                    SettingsDialogs.StatusCallback statusCb, Runnable onRefresh) {
        DesktopEnginePrefs.setEngineMode(a, DesktopEnginePrefs.MODE_CLI);
        statusCb.onStatus("تم التبديل إلى محرك CLI Hub. جاري إعادة التشغيل...");
        onRefresh.run(); host.onRestartHub(true);
    }
}
