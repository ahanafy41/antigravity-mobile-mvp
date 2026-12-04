package com.ahmed.agyhub.mobile.update;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.File;

/**
 * Launches Android's system package installer for downloaded update APKs.
 */
final class UpdateInstaller {

    private UpdateInstaller() {}

    static void launchInstaller(Activity activity, File apkFile, AppUpdateManager.StatusCallback cb) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            if (cb != null) {
                cb.onStatus("يرجى تفعيل إذن تثبيت التطبيقات من هذا المصدر ثم إعادة الضغط.");
            }
            try {
                Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(permIntent);
            } catch (ActivityNotFoundException ignored) {
            }
            return;
        }

        Uri apkUri = UpdateApkProvider.apkFileToUri(apkFile);
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(apkUri, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivity(install);
        } catch (ActivityNotFoundException e) {
            if (cb != null) cb.onStatus("تعذر فتح مثبت النظام: " + e.getMessage());
        }
    }
}
