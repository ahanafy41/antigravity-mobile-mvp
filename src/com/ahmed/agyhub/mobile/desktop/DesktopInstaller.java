package com.ahmed.agyhub.mobile.desktop;

import android.content.Context;
import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.core.DesktopReleaseParser;
import com.ahmed.agyhub.mobile.core.VersionComparator;

/**
 * Independent OTA checker, installer, and atomic updater for official Google Antigravity Desktop
 * (Linux ARM64) straight from antigravity.google/download.
 */
public final class DesktopInstaller {

    public interface Callback {
        void onProgress(String msg);
        void onComplete(boolean success, String message);
    }

    private static final String DOWNLOAD_PAGE = "https://antigravity.google/download";
    private static volatile boolean busy = false;

    private DesktopInstaller() {}

    public static void checkLatestAsync(Context ctx, Callback cb) {
        new Thread(() -> {
            try {
                cb.onProgress("جاري فحص أحدث إصدار لسطح المكتب من موقع جوجل...");
                DesktopReleaseParser.DesktopRelease rel =
                        DesktopReleaseParser.parseDownloadPage(DesktopShellUtil.fetchText(DOWNLOAD_PAGE));
                if (rel == null) { cb.onComplete(false, "تعذر قراءة أحدث إصدار من صفحة جوجل."); return; }
                String cur = DesktopEnginePrefs.getInstalledVersion(ctx);
                if (!DesktopEnginePrefs.isDesktopInstalled(ctx)) {
                    cb.onComplete(true, "أحدث إصدار من جوجل هو v" + rel.version + " (غير مثبّت لديك بعد).");
                } else if (VersionComparator.compare(rel.version, cur) > 0) {
                    cb.onComplete(true, "يتوفر تحديث جديد لمحرك سطح المكتب: v" + rel.version + " (المثبّت حالياً v" + cur + ").");
                } else {
                    cb.onComplete(true, "محرك سطح المكتب على أحدث إصدار بالفعل (v" + cur + ").");
                }
            } catch (Exception e) { cb.onComplete(false, "فشل الاتصال بموقع جوجل: " + e.getMessage()); }
        }, "agy-desktop-check").start();
    }

    public static void installOrUpdateAsync(Context ctx, boolean force, Callback cb) {
        if (busy) { cb.onProgress("عملية تثبيت أو تحديث محرك سطح المكتب جارية بالفعل."); return; }
        if (!LinuxEnv.isInstalled(ctx) || !LinuxEnv.hasProotBinary(ctx)) {
            cb.onComplete(false, "يجب تثبيت بيئة Debian لينكس أولاً قبل تثبيت محرك سطح المكتب."); return;
        }
        busy = true;
        new Thread(() -> runInstall(ctx.getApplicationContext(), force, cb), "agy-desktop-install").start();
    }

    private static void runInstall(Context ctx, boolean force, Callback cb) {
        try {
            cb.onProgress("جاري التحقق من أحدث إصدار رسمي من موقع جوجل...");
            DesktopReleaseParser.DesktopRelease rel =
                    DesktopReleaseParser.parseDownloadPage(DesktopShellUtil.fetchText(DOWNLOAD_PAGE));
            if (rel == null) { cb.onComplete(false, "تعذر العثور على رابط Linux ARM64 في صفحة جوجل."); return; }
            String cur = DesktopEnginePrefs.getInstalledVersion(ctx);
            if (!force && DesktopEnginePrefs.isDesktopInstalled(ctx) && VersionComparator.compare(rel.version, cur) <= 0) {
                cb.onComplete(true, "محرك سطح المكتب على أحدث إصدار بالفعل (v" + cur + ") — لا حاجة لإعادة التحميل.");
                return;
            }
            if (!DesktopEnginePrefs.deviceSupportsDotprod() && !DesktopEnginePrefs.hasQemuAarch64(ctx)) {
                cb.onProgress("معالج الجهاز يحتاج طبقة التوافق qemu-user، جاري التثبيت التلقائي...");
                int rc = DesktopShellUtil.runDebianCmd(ctx,
                        "apt-get update -qq && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends qemu-user");
                if (rc != 0 || !DesktopEnginePrefs.hasQemuAarch64(ctx)) {
                    cb.onComplete(false, "فشل تثبيت qemu-user داخل Debian (كود " + rc + ")."); return;
                }
            }
            cb.onProgress("جاري تحميل واستخراج Antigravity Desktop v" + rel.version + " بأمان من جوجل...");
            String dir = DesktopEnginePrefs.LINUX_DESKTOP_DIR;
            String cmd = "set -o pipefail; mkdir -p " + dir + "/stage && rm -f " + dir + "/stage/language_server"
                    + " && curl -fsSL '" + rel.downloadUrl + "' | tar -xz --wildcards --strip-components=3 -C "
                    + dir + "/stage '*/resources/bin/language_server'"
                    + " && chmod +x " + dir + "/stage/language_server"
                    + " && mv -f " + dir + "/stage/language_server " + DesktopEnginePrefs.LINUX_LS_PATH;
            int rc = DesktopShellUtil.runDebianCmd(ctx, cmd);
            if (rc != 0 || !DesktopEnginePrefs.isDesktopInstalled(ctx)) {
                cb.onComplete(false, "فشل تحميل أو استخراج language_server (كود " + rc + ")."); return;
            }
            DesktopEnginePrefs.setInstalledVersion(ctx, rel.version);
            cb.onComplete(true, "تم تثبيت/تحديث محرك سطح المكتب إلى v" + rel.version + " بنجاح!");
        } catch (Exception e) { cb.onComplete(false, "حدث خطأ أثناء التحديث: " + e.getMessage()); }
        finally { busy = false; }
    }
}
