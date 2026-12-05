package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.desktop.DesktopEngineDialogs;
import com.ahmed.agyhub.mobile.update.AppUpdateManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;

public final class SettingsServerScreen {

    public final View view;
    private final Button engineBtn, autoUpdateToggleBtn, updateTokenBtn;

    public SettingsServerScreen(Activity activity, Runnable onBack, SettingsController.Host host,
                                SettingsDialogs.StatusCallback statusCb, Runnable onRefresh) {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع إلى قائمة الإعدادات", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> onBack.run());
        col.addView(backBtn);
        col.addView(UiTheme.makeSectionHeading(activity, "التحكم في الخادم والسجلات"));

        TextView logText = UiTheme.makeOutputBox(activity, "اضغط تحديث السجل لعرض آخر مخرجات الخادم.");

        addBtn(activity, col, "إعادة تشغيل خادم أنتي جرافيتي", UiTheme.PRIMARY, () -> {
            statusCb.onStatus("تم طلب إعادة تشغيل الخادم.");
            host.onRestartHub(true);
        });
        engineBtn = addBtn(activity, col, DesktopEngineDialogs.getButtonLabel(activity), UiTheme.SUCCESS,
                () -> DesktopEngineDialogs.show(activity, host, statusCb, logText, onRefresh));
        addBtn(activity, col, "إعادة تشغيل التطبيق بالكامل (لتحديث الصلاحيات)", UiTheme.BTN, host::onRelaunchApp);
        addBtn(activity, col, "إيقاف الخادم وإغلاق التطبيق بالكامل", UiTheme.DANGER, host::onStopAndExitApp);
        addBtn(activity, col, "تحديث ونسخ سجل الخادم (hub.log)", UiTheme.SUCCESS, () -> {
            String t = readLogTail(activity, 50);
            logText.setText(t);
            UiTheme.copyToClipboard(activity, "سجل خادم أنتي جرافيتي", t);
            statusCb.onStatus("تم تحديث ونسخ سجل الخادم.");
        });

        col.addView(UiTheme.makeSectionHeading(activity, "تحديثات Antigravity التلقائية (OTA)"));
        addBtn(activity, col, "التحقق من تحديث التطبيق الآن (v" + AppVersionInfo.getAppVersion(activity)
                + " | CLI v" + AppVersionInfo.getAntigravityCliVersion(activity) + ")", UiTheme.PRIMARY,
                () -> AppUpdateManager.checkForUpdates(activity, true, msg -> {
                    statusCb.onStatus(msg);
                    activity.runOnUiThread(() -> logText.setText(msg));
                }));

        autoUpdateToggleBtn = addBtn(activity, col, "الفحص التلقائي عند الفتح", UiTheme.BTN, () -> {
            boolean next = !AppUpdateManager.isAutoCheckEnabled(activity);
            AppUpdateManager.setAutoCheckEnabled(activity, next);
            statusCb.onStatus("الفحص التلقائي للتحديثات: " + (next ? "مفعّل" : "معطّل"));
            onRefresh.run();
        });
        updateTokenBtn = addBtn(activity, col, "توكن GitHub للتحديث", UiTheme.BTN,
                () -> AppUpdateManager.showTokenConfigDialog(activity, msg -> { statusCb.onStatus(msg); onRefresh.run(); }));

        col.addView(logText);
        scroll.addView(col);
        this.view = scroll;
    }

    private static Button addBtn(Activity a, LinearLayout col, String text, int color, Runnable onClick) {
        Button b = UiTheme.makeFullWidthButton(a, text, color); b.setOnClickListener(v -> onClick.run()); col.addView(b); return b;
    }

    public void refresh(Activity a) {
        engineBtn.setText(DesktopEngineDialogs.getButtonLabel(a));
        autoUpdateToggleBtn.setText("الفحص التلقائي للتحديثات عند الفتح: " + (AppUpdateManager.isAutoCheckEnabled(a) ? "مفعّل" : "معطّل"));
        updateTokenBtn.setText("توكن GitHub للتحديث: " + (AppUpdateManager.hasGitHubToken(a) ? "محفوظ (اضغط للتعديل)" : "غير محفوظ (للمستودع الخاص)"));
    }

    private static String readLogTail(Activity a, int maxLines) {
        File logFile = new File(a.getFilesDir(), "hub.log");
        if (!logFile.exists()) return "لا يوجد سجل تشغيل بعد.";
        Deque<String> lines = new ArrayDeque<>(maxLines + 2);
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(logFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) { if (lines.size() >= maxLines) lines.removeFirst(); lines.addLast(line); }
        } catch (IOException e) { return "تعذر قراءة السجل: " + e.getMessage(); }
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        return sb.length() == 0 ? "السجل فارغ." : sb.toString();
    }
}
