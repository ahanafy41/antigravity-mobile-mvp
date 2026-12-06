package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;

public final class WelcomeDialog {

    private WelcomeDialog() {
    }

    public static void show(Activity activity, Runnable onStartInstall, Runnable onSkip) {
        String details = "سيتم الآن تجهيز البيئة الأساسية في نحو دقيقة:\n"
                + "- نظام Debian 13 (نحو 35 ميجابايت)\n"
                + "- الأدوات الأساسية (Python و Git و SSH)\n"
                + "- أدوات التحكم في الهاتف\n\n"
                + "يمكنك تثبيت إضافات أخرى لاحقاً من الإعدادات.";

        new AlertDialog.Builder(activity)
                .setTitle("مرحباً في Antigravity")
                .setMessage(details)
                .setCancelable(false)
                .setPositiveButton("ابدأ التجهيز", (d, w) -> onStartInstall.run())
                .setNegativeButton("تخطي الآن", (d, w) -> onSkip.run())
                .show();
    }
}
