package com.ahmed.agyhub.mobile.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.LinuxEnv;

public final class SettingsPermsScreen {

    public final View view;
    private final Button wakeLockBtn, batteryBtn, micBtn, locBtn, camBtn, writeSettingsBtn, storageBtn;

    public SettingsPermsScreen(Activity activity, Runnable onBack, SettingsController.Host host,
                               SettingsDialogs.StatusCallback statusCb, Runnable onRefresh) {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> onBack.run());
        col.addView(backBtn);
        col.addView(UiTheme.makeSectionHeading(activity, "الصلاحيات والطاقة"));

        wakeLockBtn = UiTheme.makeFullWidthButton(activity, "البقاء نشطاً في الخلفية: جارٍ الفحص...", UiTheme.PRIMARY);
        wakeLockBtn.setOnClickListener(v -> {
            Intent i = new Intent(activity, HubService.class).setAction(HubService.ACTION_TOGGLE_WAKELOCK);
            if (Build.VERSION.SDK_INT >= 26) activity.startForegroundService(i);
            else activity.startService(i);
            statusCb.onStatus(!HubService.isWakeLockPreferred(activity) ? "تم تفعيل البقاء نشطاً في الخلفية." : "تم إيقاف البقاء نشطاً في الخلفية.");
            wakeLockBtn.postDelayed(onRefresh, 300);
        });
        col.addView(wakeLockBtn);

        batteryBtn = addBtn(activity, col, "استثناء البطارية", UiTheme.BTN, () -> PermissionIntentHelper.openBatterySettings(activity, statusCb));
        micBtn = addBtn(activity, col, "الميكروفون", UiTheme.BTN, host::onRequestMicPermission);
        locBtn = addBtn(activity, col, "الموقع", UiTheme.BTN, host::onRequestLocationPermission);
        camBtn = addBtn(activity, col, "الكاميرا", UiTheme.BTN, host::onRequestCameraPermission);
        writeSettingsBtn = addBtn(activity, col, "تعديل السطوع", UiTheme.BTN, () -> PermissionIntentHelper.openWriteSettings(activity, statusCb));
        storageBtn = addBtn(activity, col, "الوصول إلى الملفات", UiTheme.BTN, host::onRequestAllFilesPermission);

        TextView outBox = UiTheme.makeOutputBox(activity, "لا توجد نتائج بعد.");
        addBtn(activity, col, "اختبار الوصول إلى التخزين", UiTheme.SUCCESS, () -> {
            statusCb.onStatus("جارٍ اختبار التخزين...");
            new Thread(() -> {
                String res = LinuxEnv.testSdcardAccess(activity);
                statusCb.onStatus("اكتمل اختبار التخزين.");
                activity.runOnUiThread(() -> outBox.setText(res));
            }, "agy-test-sd").start();
        });
        addBtn(activity, col, "إعدادات إشعارات التطبيق", UiTheme.BTN, () -> PermissionIntentHelper.openNotifications(activity, statusCb));
        col.addView(outBox);
        scroll.addView(col);
        this.view = scroll;
    }

    private static Button addBtn(Activity a, LinearLayout col, String text, int color, Runnable onClick) {
        Button b = UiTheme.makeFullWidthButton(a, text, color); b.setOnClickListener(v -> onClick.run()); col.addView(b); return b;
    }

    public void refresh(Activity a, SettingsController.Host host) {
        wakeLockBtn.setText("البقاء نشطاً في الخلفية: " + (HubService.isWakeLockPreferred(a) ? "مفعّل" : "متوقف"));
        micBtn.setText("الميكروفون: " + (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ? "مسموح" : "غير مسموح"));
        boolean locOk = a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        locBtn.setText("الموقع: " + (locOk ? "مسموح" : "غير مسموح"));
        camBtn.setText("الكاميرا: " + (a.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED ? "مسموح" : "غير مسموح"));
        writeSettingsBtn.setText("تعديل السطوع: " + (Settings.System.canWrite(a) ? "مسموح" : "غير مسموح"));
        storageBtn.setText("الوصول إلى الملفات: " + (host.hasAllFilesPermission() ? "مسموح" : "غير مسموح"));
        PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
        batteryBtn.setText("استثناء البطارية: " + (pm != null && pm.isIgnoringBatteryOptimizations(a.getPackageName()) ? "مفعّل" : "غير مفعّل"));
    }
}
