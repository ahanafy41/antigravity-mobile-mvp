package com.ahmed.agyhub.mobile.update;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import com.ahmed.agyhub.mobile.core.AppUpdateChecker;
import java.io.File;

public final class AppUpdateManager {

    public interface StatusCallback {
        void onStatus(String message);
    }

    private static final String REPO_LATEST_URL =
            "https://api.github.com/repos/ahanafy41/antigravity-mobile-mvp/releases/latest";
    private static volatile boolean busy = false;

    private AppUpdateManager() {}

    public static boolean isAutoCheckEnabled(Context ctx) { return UpdatePrefs.isAutoCheckEnabled(ctx); }
    public static void setAutoCheckEnabled(Context ctx, boolean on) { UpdatePrefs.setAutoCheckEnabled(ctx, on); }
    public static boolean hasGitHubToken(Context ctx) { return UpdatePrefs.hasToken(ctx); }

    public static String getCurrentVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "0.0.0";
        } catch (Exception e) { return "0.0.0"; }
    }

    public static void checkSilentlyIfDue(Activity activity) {
        if (!UpdatePrefs.isAutoCheckEnabled(activity) || busy || !UpdatePrefs.isDueForAutoCheck(activity)) return;
        checkForUpdates(activity, false, null);
    }

    public static void showTokenConfigDialog(Activity activity, StatusCallback cb) {
        UpdateDialogHelper.showTokenConfig(activity, cb);
    }

    public static void checkForUpdates(Activity activity, boolean manual, StatusCallback cb) {
        if (busy) { if (manual && cb != null) cb.onStatus("هناك فحص أو تحميل تحديث جارٍ بالفعل."); return; }
        busy = true;
        if (manual && cb != null) cb.onStatus("جاري التحقق من أحدث إصدار على GitHub...");
        new Thread(() -> {
            try {
                UpdatePrefs.markCheckedNow(activity);
                UpdateHttpClient.HttpResponse resp = UpdateHttpClient.fetchJson(REPO_LATEST_URL, UpdatePrefs.getToken(activity));
                if (resp.code != 200) { if (manual && cb != null) cb.onStatus("فشل التحقق (HTTP " + resp.code + ")."); return; }
                AppUpdateChecker.ReleaseInfo info = AppUpdateChecker.parseGitHubReleaseJson(resp.body);
                if (info == null) { if (manual && cb != null) cb.onStatus("لم يتم العثور على APK في أحدث إصدار."); return; }
                String cur = getCurrentVersionName(activity);
                if (!AppUpdateChecker.isNewerVersion(info.version, cur)) {
                    if (manual && cb != null) cb.onStatus("أنت على أحدث إصدار بالفعل (v" + cur + ")."); return;
                }
                if (cb != null) cb.onStatus("يتوفر تحديث جديد: v" + info.version);
                activity.runOnUiThread(() -> UpdateDialogHelper.showUpdatePrompt(
                        activity, info, cur, () -> downloadAndInstall(activity, info, cb)));
            } catch (Exception e) {
                if (manual && cb != null) cb.onStatus("تعذر الاتصال بـ GitHub: " + e.getMessage());
            } finally { busy = false; }
        }, "agy-ota-check").start();
    }

    private static void downloadAndInstall(Activity act, AppUpdateChecker.ReleaseInfo info, StatusCallback cb) {
        if (busy) return;
        busy = true;
        if (cb != null) cb.onStatus("جاري بدء تحميل Antigravity v" + info.version + "...");
        new Thread(() -> {
            try {
                File dir = UpdateApkProvider.getUpdatesDir(act);
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) f.delete();
                File dest = new File(dir, "Antigravity-v" + info.version + ".apk");
                String token = UpdatePrefs.getToken(act);
                boolean useApi = token != null && !token.isEmpty() && info.assetApiUrl != null;
                UpdateHttpClient.downloadApk(useApi ? info.assetApiUrl : info.apkDownloadUrl, useApi ? token : null, useApi, dest, cb);
                if (cb != null) cb.onStatus("اكتمل تحميل التحديث! جاري فتح شاشة التثبيت...");
                act.runOnUiThread(() -> UpdateInstaller.launchInstaller(act, dest, cb));
            } catch (Exception e) { if (cb != null) cb.onStatus("فشل تحميل التحديث: " + e.getMessage()); }
            finally { busy = false; }
        }, "agy-ota-download").start();
    }
}
