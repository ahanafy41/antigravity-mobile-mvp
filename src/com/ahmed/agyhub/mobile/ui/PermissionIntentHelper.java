package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

public final class PermissionIntentHelper {

    private PermissionIntentHelper() {
    }

    public static void openWriteSettings(Activity a, SettingsDialogs.StatusCallback cb) {
        if (Settings.System.canWrite(a)) {
            cb.onStatus("صلاحية تعديل سطوع الشاشة ممنوحة بالفعل.");
            return;
        }
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.getPackageName())));
        } catch (ActivityNotFoundException e) {
            cb.onStatus("تعذر فتح إعدادات تعديل النظام.");
        }
    }

    public static void openBatterySettings(Activity a, SettingsDialogs.StatusCallback cb) {
        try {
            a.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + a.getPackageName())));
        } catch (ActivityNotFoundException e) {
            try { a.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
            catch (ActivityNotFoundException ignored) { cb.onStatus("تعذر فتح إعدادات البطارية."); }
        }
    }

    public static void openNotifications(Activity a, SettingsDialogs.StatusCallback cb) {
        try {
            a.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName()));
        } catch (ActivityNotFoundException e) {
            cb.onStatus("تعذر فتح إعدادات الإشعارات.");
        }
    }
}
