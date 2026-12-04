package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.content.Intent;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.LinuxEnv;

public final class SettingsActionRunner {

    private final Activity activity;
    private final SettingsController.Host host;
    private final SettingsDialogs.StatusCallback statusCb;
    private final Runnable onRefresh;
    private volatile boolean busy = false;

    public SettingsActionRunner(Activity activity, SettingsController.Host host,
                                SettingsDialogs.StatusCallback statusCb, Runnable onRefresh) {
        this.activity = activity;
        this.host = host;
        this.statusCb = statusCb;
        this.onRefresh = onRefresh;
    }

    public void runQuickTool(String label, String bashCmd, TextView targetBox) {
        if (!LinuxEnv.isInstalled(activity)) { statusCb.onStatus("بيئة Debian غير مثبتة بعد."); return; }
        if (busy) { statusCb.onStatus("هناك عملية أخرى قيد التنفيذ، انتظر حتى تنتهي."); return; }
        busy = true;
        statusCb.onStatus("جاري تنفيذ: " + label + "...");
        host.onAppendTerminalLine("$ " + bashCmd);
        new Thread(() -> {
            StringBuilder outBuf = new StringBuilder();
            try {
                int code = LinuxEnv.runCommandBlocking(activity, bashCmd, line -> {
                    host.onAppendTerminalLine(line);
                    if (outBuf.length() < 8000) outBuf.append(line).append('\n');
                });
                final String finalOut = outBuf.toString().trim();
                activity.runOnUiThread(() -> { if (targetBox != null && !finalOut.isEmpty()) targetBox.setText(finalOut); });
                statusCb.onStatus(code == 0 ? "تمت العملية بنجاح: " + label : "انتهت العملية (" + label + ") بكود خطأ: " + code);
            } catch (Exception e) {
                statusCb.onStatus("خطأ أثناء تنفيذ " + label + ": " + e.getMessage());
                host.onAppendTerminalLine("[خطأ] " + e.getMessage());
            } finally { busy = false; onRefresh.run(); }
        }, "agy-tool-install").start();
    }

    public void startManualReinstall() {
        if (busy) { statusCb.onStatus("هناك عملية قيد التنفيذ بالفعل، يرجى الانتظار."); return; }
        busy = true;
        statusCb.onStatus("بدأ التجهيز السريع لبيئة Debian...");
        new Thread(() -> {
            try {
                LinuxEnv.installDebian(activity, new LinuxEnv.ProgressListener() {
                    @Override public void onProgress(int pct, String headline, boolean announce) {
                        if (announce) statusCb.onStatus(headline + " (" + pct + "%)");
                        host.onAppendTerminalLine("[تجهيز " + pct + "%] " + headline);
                    }
                    @Override public void onDetailLog(String rawLine) { host.onAppendTerminalLine(rawLine); }
                });
                statusCb.onStatus("تم التجهيز بنجاح! جاري إعادة تشغيل الخادم داخل لينكس...");
                host.onRestartHub(false);
            } catch (Exception e) {
                statusCb.onStatus("فشل التجهيز: " + e.getMessage());
                host.onAppendTerminalLine("[خطأ Debian] " + e.getMessage());
            } finally { busy = false; onRefresh.run(); }
        }, "agy-debian-reinstall").start();
    }

    public void startDeleteDebian() {
        if (busy) { statusCb.onStatus("يرجى انتظار انتهاء العملية الحالية أولاً."); return; }
        busy = true;
        statusCb.onStatus("جاري حذف بيئة Debian مع الحفاظ على حسابك ومفاتيح SSH...");
        new Thread(() -> {
            try {
                host.onStopActiveTerminalCommand();
                activity.stopService(new Intent(activity, HubService.class));
                try { Thread.sleep(300); } catch (InterruptedException ignored) {}
                LinuxEnv.deleteDebian(activity);
                statusCb.onStatus("تم حذف بيئة Debian بنجاح، جاري إعادة تشغيل الخادم بالوضع الأساسي...");
                host.onRestartHub(false);
            } finally { busy = false; onRefresh.run(); }
        }, "agy-debian-delete").start();
    }
}
