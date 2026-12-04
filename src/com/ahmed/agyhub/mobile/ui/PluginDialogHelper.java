package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.core.PluginCatalogParser;
import com.ahmed.agyhub.mobile.plugins.PluginStoreManager;

import java.util.Locale;

public final class PluginDialogHelper {

    private PluginDialogHelper() {
    }

    public static String formatSize(long bytes) {
        if (bytes >= 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        return Math.max(1L, bytes / 1024L) + " KB";
    }

    public static void showDialog(Activity activity, PluginCatalogParser.PluginEntry entry, boolean installed,
                                  TextView statusBox, PluginsScreenController.Host host, Runnable onRefresh) {
        String msg = "الإصدار: " + entry.version + "\nالحجم: " + formatSize(entry.sizeBytes) + "\n\n"
                + entry.description + "\n\n"
                + (installed ? "الإضافة مثبتة ومفعّلة حالياً." : "اضغط تثبيت لتحميل الإضافة وتفعيلها فوراً.");

        AlertDialog.Builder b = new AlertDialog.Builder(activity).setTitle(entry.displayName).setMessage(msg);
        if (installed) {
            b.setPositiveButton("إزالة الإضافة", (d, w) -> {
                PluginStoreManager.uninstallPlugin(activity, entry.id);
                String done = "تمت إزالة " + entry.displayName + ". أعد تشغيل الخادم لتطبيق التغيير.";
                statusBox.setText(done);
                host.onLiveStatus(done);
                onRefresh.run();
            });
        } else {
            b.setPositiveButton("تثبيت وتفعيل الآن", (d, w) -> installAsync(activity, entry, statusBox, host, onRefresh));
        }
        b.setNegativeButton("إغلاق", null).show();
    }

    private static void installAsync(Activity activity, PluginCatalogParser.PluginEntry entry, TextView statusBox,
                                     PluginsScreenController.Host host, Runnable onRefresh) {
        host.onLiveStatus("بدأ تثبيت " + entry.displayName + "...");
        statusBox.setText("جاري التحميل...");
        new Thread(() -> {
            try {
                PluginStoreManager.installPlugin(activity, entry, msg -> {
                    host.onLiveStatus(msg);
                    activity.runOnUiThread(() -> statusBox.setText(msg));
                });
                onRefresh.run();
                activity.runOnUiThread(() -> new AlertDialog.Builder(activity)
                        .setTitle("تم التثبيت بنجاح")
                        .setMessage("تم تثبيت وتفعيل " + entry.displayName + ".\nهل تريد إعادة تشغيل خادم Antigravity الآن لتظهر أدواتها فوراً؟")
                        .setPositiveButton("إعادة تشغيل الخادم الآن", (d, w) -> host.onRestartHubRequested())
                        .setNegativeButton("لاحقاً", null).show());
            } catch (Exception e) {
                String err = "فشل تثبيت " + entry.displayName + ": " + e.getMessage();
                host.onLiveStatus(err);
                activity.runOnUiThread(() -> statusBox.setText(err));
            }
        }, "agy-plugin-install").start();
    }
}
