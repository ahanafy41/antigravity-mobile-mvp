package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;

public final class WelcomeDialog {

    private WelcomeDialog() {
    }

    public static void show(Activity activity, Runnable onStartInstall, Runnable onSkip) {
        String details = "أهلاً بك في Antigravity — بيئة ذكاء اصطناعي وتطوير كاملة على أندرويد ومتوافقة مع قارئات الشاشة.\n\n"
                + "في التشغيل الأول، سنجهّز لك النظام السريع في حوالي دقيقة واحدة فقط:\n"
                + "- تحميل نواة Debian 13 الخفيفة (~35 ميجابايت).\n"
                + "- تثبيت الأدوات الأساسية السريعة (Python 3 و Git و SSH و tmux و curl و jq).\n"
                + "- تفعيل جسر أندرويد الرسمي (23 أداة للتحكم الآمن في هاتفك).\n\n"
                + "يمكنك لاحقاً من الإعدادات تثبيت باقات إضافية بضغطة زر متى احتجتها (مثل Node.js أو FFmpeg أو متجر إضافات أندرويد).";

        new AlertDialog.Builder(activity)
                .setTitle("مرحباً بك في Antigravity")
                .setMessage(details)
                .setCancelable(false)
                .setPositiveButton("ابدأ التجهيز السريع (~دقيقة)", (d, w) -> onStartInstall.run())
                .setNegativeButton("تخطي الآن (الوضع الأساسي)", (d, w) -> onSkip.run())
                .show();
    }
}
