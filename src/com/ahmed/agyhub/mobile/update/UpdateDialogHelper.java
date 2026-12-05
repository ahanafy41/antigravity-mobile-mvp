package com.ahmed.agyhub.mobile.update;

import android.app.Activity;
import android.app.AlertDialog;

import com.ahmed.agyhub.mobile.core.AppUpdateChecker;

final class UpdateDialogHelper {

    private UpdateDialogHelper() {
    }

    static void showUpdatePrompt(Activity act, AppUpdateChecker.ReleaseInfo info, String cur, Runnable onInstall) {
        if (act.isFinishing() || act.isDestroyed()) return;
        long mb = info.apkSizeBytes > 0 ? Math.max(1L, info.apkSizeBytes / (1024 * 1024)) : 65L;
        String msg = "الإصدار الحالي: v" + cur + "\nالإصدار الجديد: v" + info.version + " (~" + mb + " ميجابايت)\n\n"
                + (info.releaseNotes.isEmpty() ? "يتضمن تحديثات وتحسينات جديدة." : info.releaseNotes);
        new AlertDialog.Builder(act).setTitle("تحديث جديد متاح: Antigravity v" + info.version).setMessage(msg)
                .setPositiveButton("تحديث وتثبيت الآن", (d, w) -> onInstall.run())
                .setNegativeButton("لاحقاً", null).show();
    }
}
