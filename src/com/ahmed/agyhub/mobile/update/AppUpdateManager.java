package com.ahmed.agyhub.mobile.update;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.ahmed.agyhub.mobile.core.AppUpdateChecker;
import com.ahmed.agyhub.mobile.core.SetupProgressFormatter;
import com.ahmed.agyhub.mobile.ui.UiTheme;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Self-contained In-App OTA Updater for Nexus Shell.
 * Checks GitHub Releases, downloads newer APKs into <cacheDir>/updates/,
 * and launches Android's package installer via UpdateApkProvider.
 */
public final class AppUpdateManager {

    public interface StatusCallback {
        void onStatus(String message);
    }

    private static final String REPO_LATEST_URL =
            "https://api.github.com/repos/ahanafy41/antigravity-mobile-mvp/releases/latest";
    private static final String PREFS_NAME = "agy_update_prefs";
    private static final String PREF_AUTO_CHECK = "auto_check_enabled";
    private static final String PREF_LAST_CHECK_MS = "last_check_ms";
    private static final String PREF_GH_TOKEN = "github_token";
    private static final long CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L;

    private static volatile boolean checkInFlight = false;
    private static volatile boolean downloadInFlight = false;

    private AppUpdateManager() {}

    public static boolean isAutoCheckEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(PREF_AUTO_CHECK, true);
    }

    public static void setAutoCheckEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(PREF_AUTO_CHECK, enabled).apply();
    }

    public static void saveGitHubToken(Context ctx, String token) {
        String clean = token == null ? "" : token.trim();
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(PREF_GH_TOKEN, clean).apply();
    }

    public static boolean hasGitHubToken(Context ctx) {
        String t = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREF_GH_TOKEN, "");
        return t != null && !t.isEmpty();
    }

    public static String getCurrentVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "0.0.0";
        } catch (Exception e) {
            return "0.0.0";
        }
    }

    public static void checkSilentlyIfDue(Activity activity) {
        if (!isAutoCheckEnabled(activity) || checkInFlight || downloadInFlight) return;
        SharedPreferences sp = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long last = sp.getLong(PREF_LAST_CHECK_MS, 0L);
        if (now - last < CHECK_INTERVAL_MS) return;
        checkForUpdates(activity, false, null);
    }

    public static void checkForUpdates(Activity activity, boolean manual, StatusCallback cb) {
        if (checkInFlight || downloadInFlight) {
            if (manual && cb != null) cb.onStatus("هناك فحص أو تحميل تحديث جارٍ بالفعل.");
            return;
        }
        checkInFlight = true;
        if (manual && cb != null) cb.onStatus("جاري التحقق من أحدث إصدار على GitHub...");

        new Thread(() -> {
            try {
                activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().putLong(PREF_LAST_CHECK_MS, System.currentTimeMillis()).apply();

                String token = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(PREF_GH_TOKEN, "");
                HttpResponse resp = fetchReleaseJson(token);

                if (resp.code == 404 || resp.code == 401 || resp.code == 403) {
                    if (manual) {
                        String msg = "تعذر الوصول إلى GitHub Releases (كود " + resp.code + "). "
                                + "إذا كان المستودع خاصاً (Private)، أضف توكن GitHub من الزر المخصص.";
                        if (cb != null) cb.onStatus(msg);
                    }
                    return;
                }
                if (resp.code != 200) {
                    if (manual && cb != null) {
                        cb.onStatus("فشل التحقق من التحديث (HTTP " + resp.code + ").");
                    }
                    return;
                }

                AppUpdateChecker.ReleaseInfo info = AppUpdateChecker.parseGitHubReleaseJson(resp.body);
                if (info == null) {
                    if (manual && cb != null) cb.onStatus("لم يتم العثور على ملف APK في أحدث إصدار.");
                    return;
                }

                String current = getCurrentVersionName(activity);
                if (!AppUpdateChecker.isNewerVersion(info.version, current)) {
                    if (manual && cb != null) {
                        cb.onStatus("أنت على أحدث إصدار بالفعل (v" + current + ").");
                    }
                    return;
                }

                if (cb != null) {
                    cb.onStatus("يتوفر تحديث جديد: v" + info.version + " (الحالي v" + current + ")");
                }
                activity.runOnUiThread(() -> showUpdateAvailableDialog(activity, info, current, cb));
            } catch (Exception e) {
                if (manual && cb != null) {
                    cb.onStatus("تعذر الاتصال بـ GitHub: " + e.getMessage());
                }
            } finally {
                checkInFlight = false;
            }
        }, "agy-ota-check").start();
    }

    public static void showTokenConfigDialog(Activity activity, StatusCallback cb) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiTheme.dp(activity, 16), UiTheme.dp(activity, 12),
                UiTheme.dp(activity, 16), UiTheme.dp(activity, 8));

        EditText tokenIn = new EditText(activity);
        tokenIn.setHint("الصق توكن GitHub (ghp_...) أو اتركه فارغاً للمسح");
        tokenIn.setSingleLine(true);
        tokenIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(tokenIn);

        new AlertDialog.Builder(activity)
                .setTitle("توكن GitHub للتحديث التلقائي")
                .setMessage("يُستخدم فقط للوصول إلى الإصدارات إذا كان مستودعك خاصاً (Private).")
                .setView(layout)
                .setPositiveButton("حفظ", (d, w) -> {
                    String val = tokenIn.getText().toString().trim();
                    saveGitHubToken(activity, val);
                    if (cb != null) {
                        cb.onStatus(val.isEmpty()
                                ? "تم مسح توكن GitHub."
                                : "تم حفظ توكن GitHub بأمان للتحديث التلقائي.");
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private static void showUpdateAvailableDialog(Activity activity, AppUpdateChecker.ReleaseInfo info,
                                                  String currentVersion, StatusCallback cb) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        long mb = info.apkSizeBytes > 0 ? Math.max(1L, info.apkSizeBytes / (1024 * 1024)) : 61L;
        String msg = "الإصدار الحالي: v" + currentVersion + "\n"
                + "الإصدار الجديد: v" + info.version + " (~" + mb + " ميجابايت)\n\n"
                + (info.releaseNotes.isEmpty() ? "يتضمن تحديثات وتحسينات جديدة." : info.releaseNotes)
                + "\n\nسيتم التثبيت فوق النسخة الحالية بدون مسح Debian أو حسابك.";

        new AlertDialog.Builder(activity)
                .setTitle("تحديث جديد متاح: Antigravity v" + info.version)
                .setMessage(msg)
                .setPositiveButton("تحديث وتثبيت الآن", (d, w) -> startDownloadAndInstall(activity, info, cb))
                .setNegativeButton("لاحقاً", null)
                .show();
    }

    private static void startDownloadAndInstall(Activity activity, AppUpdateChecker.ReleaseInfo info,
                                                StatusCallback cb) {
        if (downloadInFlight) return;
        downloadInFlight = true;
        if (cb != null) cb.onStatus("جاري بدء تحميل Antigravity v" + info.version + "...");

        new Thread(() -> {
            try {
                File updatesDir = UpdateApkProvider.getUpdatesDir(activity);
                File[] oldFiles = updatesDir.listFiles();
                if (oldFiles != null) {
                    for (File old : oldFiles) {
                        //noinspection ResultOfMethodCallIgnored
                        old.delete();
                    }
                }
                File dest = new File(updatesDir, "Antigravity-v" + info.version + ".apk");
                String token = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(PREF_GH_TOKEN, "");

                boolean useApiAsset = token != null && !token.isEmpty()
                        && info.assetApiUrl != null && !info.assetApiUrl.isEmpty();
                String downloadUrl = useApiAsset ? info.assetApiUrl : info.apkDownloadUrl;

                downloadApk(downloadUrl, useApiAsset ? token : null, useApiAsset, dest, cb);
                if (cb != null) cb.onStatus("اكتمل تحميل التحديث! جاري فتح شاشة التثبيت...");
                activity.runOnUiThread(() -> launchApkInstaller(activity, dest, cb));
            } catch (Exception e) {
                if (cb != null) cb.onStatus("فشل تحميل التحديث: " + e.getMessage());
            } finally {
                downloadInFlight = false;
            }
        }, "agy-ota-download").start();
    }

    private static void launchApkInstaller(Activity activity, File apkFile, StatusCallback cb) {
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

    private static final class HttpResponse {
        final int code;
        final String body;

        HttpResponse(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private static HttpResponse fetchReleaseJson(String token) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(REPO_LATEST_URL).openConnection();
        try {
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "NexusShell-Updater");
            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            String body = "";
            if (is != null) {
                try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
                    body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return new HttpResponse(code, body);
        } finally {
            conn.disconnect();
        }
    }

    private static void downloadApk(String urlStr, String token, boolean apiAsset,
                                    File dest, StatusCallback cb) throws IOException {
        String current = urlStr;
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(45000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "NexusShell-Updater");
            if (apiAsset && token != null && current.contains("api.github.com")) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
                conn.setRequestProperty("Accept", "application/octet-stream");
            }
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new IOException("Redirect without Location");
                current = loc;
                continue;
            }
            if (code != 200) {
                conn.disconnect();
                throw new IOException("HTTP " + code);
            }
            break;
        }
        if (conn == null) throw new IOException("تعذر فتح الاتصال");

        long total = conn.getContentLengthLong();
        try (InputStream is = conn.getInputStream();
             FileOutputStream fos = new FileOutputStream(dest)) {
            byte[] buf = new byte[32768];
            long downloaded = 0L;
            int lastBucket = 0;
            int n;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n);
                downloaded += n;
                if (total > 0 && cb != null) {
                    int pct = (int) ((downloaded * 100) / total);
                    int bucket = SetupProgressFormatter.downloadBucket(pct);
                    if (bucket > lastBucket) {
                        lastBucket = bucket;
                        cb.onStatus("جاري تحميل التحديث: " + bucket + "%");
                    }
                }
            }
        } finally {
            conn.disconnect();
        }
    }
}
