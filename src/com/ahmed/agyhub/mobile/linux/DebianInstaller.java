package com.ahmed.agyhub.mobile.linux;

import android.content.Context;

import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.TarExtractor;
import com.ahmed.agyhub.mobile.core.SetupProgressFormatter;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Installs Debian 13 ARM64 rootfs + essential packages and builds optional pack commands.
 */
public final class DebianInstaller {

    public static final String DEBIAN_ROOTFS_URL =
            "https://github.com/termux/proot-distro/releases/download/v4.29.0/debian-trixie-aarch64-pd-v4.29.0.tar.xz";
    public static final String ESSENTIAL_APT = "bash curl ca-certificates git python3 tmux openssh-client jq unzip "
            + com.ahmed.agyhub.mobile.core.LinuxEnvConfigDefaults.EXTRA_AGENT_APT;
    public static final String PACK_NODE = "nodejs npm";
    public static final String PACK_MEDIA = "python3-pip python3-venv ffmpeg";
    public static final String PACK_BUILD = "build-essential sqlite3";
    public static final String FULL_APT = ESSENTIAL_APT + " " + PACK_NODE + " " + PACK_MEDIA + " " + PACK_BUILD;

    private DebianInstaller() {}

    public static void install(Context ctx, LinuxEnv.ProgressListener listener) throws IOException {
        File libDir = new File(ctx.getApplicationInfo().nativeLibraryDir);
        File xzBin = new File(libDir, "libxz.so");
        if (!new File(libDir, "libproot.so").exists() || !xzBin.exists()) {
            throw new IOException("ملفات proot أو xz غير موجودة داخل التطبيق.");
        }
        File rootfs = LinuxPaths.getRootfsDir(ctx);
        File archive = new File(ctx.getCacheDir(), "debian-rootfs.tar.xz");
        if (archive.exists()) archive.delete();

        if (listener != null) listener.onProgress(5, "الخطوة 1 من 4: جاري تحميل نواة لينكس الخفيفة (~35 ميجابايت)...", true);
        LinuxFsUtils.downloadWithProgress(DEBIAN_ROOTFS_URL, archive, listener);
        if (listener != null) listener.onProgress(38, "الخطوة 2 من 4: جاري فك وتجهيز ملفات النظام، ثواني قليلة...", true);

        LinuxFsUtils.deleteRecursive(rootfs);
        if (!rootfs.mkdirs()) throw new IOException("تعذر إنشاء مجلد بيئة لينكس.");
        extractXzTar(xzBin, archive, rootfs, listener);

        if (listener != null) listener.onProgress(55, "الخطوة 3 من 4: جاري تهيئة مساحة العمل وجسر أندرويد...", true);
        RootfsConfigWriter.configureBase(ctx, rootfs);

        String cmd = buildEssentialCmd()
                + " && if [ ! -f /root/.ssh/id_ed25519 ]; then mkdir -p /root/.ssh && chmod 700 /root/.ssh && "
                + "ssh-keygen -t ed25519 -N '' -C 'antigravity-mobile' -f /root/.ssh/id_ed25519; fi";
        final String[] last = {""};
        int code = ProotProcessFactory.runCommandBlocking(ctx, cmd, line -> {
            if (line == null || line.trim().isEmpty()) return;
            if (listener != null) listener.onDetailLog(line);
            SetupProgressFormatter.AptStage st = SetupProgressFormatter.mapAptLineToStage(line);
            if (st != null && !st.key.equals(last[0])) {
                last[0] = st.key;
                if (listener != null) listener.onProgress(st.percent, st.message, true);
            }
        });
        if (code != 0) throw new IOException("فشل تثبيت الأدوات الأساسية في Debian (كود: " + code + ")");

        try (FileWriter fw = new FileWriter(LinuxPaths.getReadyMarker(ctx))) { fw.write("ready-v0.7.1\n"); }
        if (listener != null) listener.onProgress(100, "الخطوة 4 من 4: اكتمل التجهيز السريع بنجاح!", true);
    }

    private static void extractXzTar(File xzBin, File archive, File rootfs, LinuxEnv.ProgressListener listener)
            throws IOException {
        ProcessBuilder pb = new ProcessBuilder(xzBin.getAbsolutePath(), "-dc", archive.getAbsolutePath());
        pb.environment().remove("LD_LIBRARY_PATH");
        Process proc = pb.start();
        final boolean[] half = {false};
        try {
            TarExtractor.extract(proc.getInputStream(), rootfs, 1, (files, bytes) -> {
                if (!half[0] && files >= 1800 && listener != null) {
                    half[0] = true;
                    listener.onProgress(48, "الخطوة 2 من 4: قطعنا نصف الطريق في تجهيز الملفات...", true);
                }
                if (listener != null) listener.onDetailLog("فك ملفات Debian: " + files + " ملف");
            });
            if (proc.waitFor() != 0) throw new IOException("فشل فك ضغط xz");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("تم إيقاف فك الضغط.");
        } finally {
            proc.destroy();
            //noinspection ResultOfMethodCallIgnored
            archive.delete();
        }
    }

    public static String buildEssentialCmd() { return "apt-get update && apt-get install -y --no-install-recommends " + ESSENTIAL_APT + " && apt-get clean && rm -rf /var/lib/apt/lists/*"; }
    public static String buildNodeCmd() { return "apt-get update && apt-get install -y --no-install-recommends " + PACK_NODE + " && apt-get clean && rm -rf /var/lib/apt/lists/* && echo 'تم تثبيت Node.js و npm.'"; }
    public static String buildMediaCmd() { return "apt-get update && apt-get install -y --no-install-recommends " + PACK_MEDIA + " && rm -f /usr/lib/python*/EXTERNALLY-MANAGED && (command -v yt-dlp >/dev/null 2>&1 || pip install --no-cache-dir yt-dlp) && apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip && echo 'تم تثبيت باقة الميديا و Python.'"; }
    public static String buildBuildCmd() { return "apt-get update && apt-get install -y --no-install-recommends " + PACK_BUILD + " && apt-get clean && rm -rf /var/lib/apt/lists/* && echo 'تم تثبيت باقة المترجمات و SQLite3.'"; }
    public static String buildFullCmd() { return "apt-get update && apt-get install -y --no-install-recommends " + FULL_APT + " && rm -f /usr/lib/python*/EXTERNALLY-MANAGED && (command -v yt-dlp >/dev/null 2>&1 || pip install --no-cache-dir yt-dlp) && apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip"; }
}
