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
        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع إلى قائمة الإعدادات", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> onBack.run());
        col.addView(backBtn);
        col.addView(UiTheme.makeSectionHeading(activity, "الصلاحيات والطاقة"));

        wakeLockBtn = UiTheme.makeFullWidthButton(activity, "WakeLock: جاري الفحص...", UiTheme.PRIMARY);
        wakeLockBtn.setOnClickListener(v -> {
            Intent i = new Intent(activity, HubService.class).setAction(HubService.ACTION_TOGGLE_WAKELOCK);
            if (Build.VERSION.SDK_INT >= 26) activity.startForegroundService(i);
            else activity.startService(i);
            statusCb.onStatus(!HubService.isWakeLockPreferred(activity) ? "تم تفعيل WakeLock للاستمرارية 24/7." : "تم إيقاف WakeLock مؤقتاً.");
            wakeLockBtn.postDelayed(onRefresh, 300);
        });
        col.addView(wakeLockBtn);

        batteryBtn = addBtn(activity, col, "استثناء التطبيق من تحسين البطارية", UiTheme.BTN, () -> PermissionIntentHelper.openBatterySettings(activity, statusCb));
        micBtn = addBtn(activity, col, "صلاحية الميكروفون (للمحادثة والتسجيل)", UiTheme.BTN, host::onRequestMicPermission);
        locBtn = addBtn(activity, col, "صلاحية الموقع الجغرافي (GPS ومسح الواي فاي)", UiTheme.BTN, host::onRequestLocationPermission);
        camBtn = addBtn(activity, col, "صلاحية الكاميرا (التقاط الصور)", UiTheme.BTN, host::onRequestCameraPermission);
        writeSettingsBtn = addBtn(activity, col, "صلاحية تعديل سطوع الشاشة (WRITE_SETTINGS)", UiTheme.BTN, () -> PermissionIntentHelper.openWriteSettings(activity, statusCb));
        storageBtn = addBtn(activity, col, "صلاحية الوصول لملفات الموبايل وكارت الميموري", UiTheme.BTN, host::onRequestAllFilesPermission);

        TextView outBox = UiTheme.makeOutputBox(activity, "نتيجة اختبار التخزين والصلاحيات ستظهر هنا.");
        addBtn(activity, col, "اختبار القراءة والكتابة على /sdcard و /ext_sd", UiTheme.SUCCESS, () -> {
            statusCb.onStatus("جاري اختبار القراءة والكتابة على الذاكرة وكارت الميموري...");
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
        wakeLockBtn.setText("WakeLock (تشغيل 24/7 في الخلفية): " + (HubService.isWakeLockPreferred(a) ? "مفعّل (اضغط للإيقاف المؤقت)" : "متوقف (اضغط للتشغيل)"));
        micBtn.setText("صلاحية الميكروفون: " + (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));
        boolean locOk = a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        locBtn.setText("صلاحية الموقع الجغرافي (GPS): " + (locOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));
        camBtn.setText("صلاحية الكاميرا (CAMERA): " + (a.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));
        writeSettingsBtn.setText("صلاحية تعديل سطوع الشاشة: " + (Settings.System.canWrite(a) ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));
        storageBtn.setText("صلاحية الملفات (/sdcard و /ext_sd): " + (host.hasAllFilesPermission() ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));
        PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
        batteryBtn.setText("استثناء تحسين البطارية: " + (pm != null && pm.isIgnoringBatteryOptimizations(a.getPackageName()) ? "مفعّل" : "غير مفعّل (اضغط للتفعيل)"));
    }
}
