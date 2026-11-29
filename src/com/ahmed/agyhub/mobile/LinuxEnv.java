package com.ahmed.agyhub.mobile;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.system.ErrnoException;
import android.system.Os;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

public final class LinuxEnv {

    public static final String DEBIAN_ROOTFS_URL =
            "https://github.com/termux/proot-distro/releases/download/v4.29.0/debian-trixie-aarch64-pd-v4.29.0.tar.xz";

    public interface StatusListener {
        void onStatus(String message);
    }

    public interface OutputListener {
        void onLine(String line);
    }

    private LinuxEnv() {}

    public static File getRootfsDir(Context ctx) {
        return new File(ctx.getFilesDir(), "debian-rootfs");
    }

    public static File getReadyMarker(Context ctx) {
        return new File(getRootfsDir(ctx), ".agy_debian_ready");
    }

    public static File getPersistentGeminiDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), ".gemini");
        if (!d.exists()) {
            //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        }
        return d;
    }

    public static boolean isInstalled(Context ctx) {
        File rootfs = getRootfsDir(ctx);
        return getReadyMarker(ctx).exists() && new File(rootfs, "usr/bin/env").exists();
    }

    public static boolean hasProotBinary(Context ctx) {
        return new File(ctx.getApplicationInfo().nativeLibraryDir, "libproot.so").exists();
    }

    public static ProcessBuilder buildProotProcess(Context ctx, String cwdInLinux, String... command) {
        String libDir = ctx.getApplicationInfo().nativeLibraryDir;
        File prootBin = new File(libDir, "libproot.so");
        File loader = new File(libDir, "libproot_loader.so");
        File loader32 = new File(libDir, "libproot_loader32.so");
        File rootfs = getRootfsDir(ctx);
        File prootTmp = new File(ctx.getCacheDir(), "proot-tmp");
        File linuxTmp = new File(ctx.getCacheDir(), "linux-tmp");
        File geminiDir = getPersistentGeminiDir(ctx);
        File workspace = new File(rootfs, "root/workspace");

        //noinspection ResultOfMethodCallIgnored
        prootTmp.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        linuxTmp.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        workspace.mkdirs();

        List<String> args = new ArrayList<>();
        args.add(prootBin.getAbsolutePath());
        args.add("--link2symlink");
        args.add("-0");
        args.add("-r");
        args.add(rootfs.getAbsolutePath());
        args.add("-b");
        args.add("/dev");
        args.add("-b");
        args.add("/proc");
        args.add("-b");
        args.add("/sys");
        args.add("-b");
        args.add("/system");
        args.add("-b");
        args.add("/vendor");
        if (new File("/apex").exists()) {
            args.add("-b");
            args.add("/apex");
        }
        args.add("-b");
        args.add(libDir + ":" + libDir);
        args.add("-b");
        args.add(geminiDir.getAbsolutePath() + ":/root/.gemini");
        args.add("-b");
        args.add(linuxTmp.getAbsolutePath() + ":/tmp");

        File sdcard = Environment.getExternalStorageDirectory();
        if (sdcard != null && sdcard.exists()) {
            String extPath = sdcard.getAbsolutePath();
            File mntSd = new File(rootfs, "sdcard");
            File mntEmu = new File(rootfs, "storage/emulated/0");
            //noinspection ResultOfMethodCallIgnored
            mntSd.mkdirs();
            //noinspection ResultOfMethodCallIgnored
            mntEmu.mkdirs();

            args.add("-b");
            args.add(extPath + ":/sdcard");
            args.add("-b");
            args.add(extPath + ":/storage/emulated/0");

            File wsSdLink = new File(workspace, "sdcard");
            if (!wsSdLink.exists()) {
                try {
                    Os.symlink("/sdcard", wsSdLink.getAbsolutePath());
                } catch (ErrnoException ignored) {
                }
            }
        }

        args.add("-w");
        args.add(cwdInLinux != null ? cwdInLinux : "/root/workspace");

        for (String c : command) {
            args.add(c);
        }

        ProcessBuilder pb = new ProcessBuilder(args);
        pb.directory(ctx.getFilesDir());
        pb.redirectErrorStream(true);

        Map<String, String> env = pb.environment();
        env.remove("LD_LIBRARY_PATH");
        env.remove("LD_PRELOAD");
        env.put("PROOT_TMP_DIR", prootTmp.getAbsolutePath());
        if (loader.exists()) {
            env.put("PROOT_LOADER", loader.getAbsolutePath());
        }
        if (loader32.exists()) {
            env.put("PROOT_LOADER_32", loader32.getAbsolutePath());
        }
        env.put("HOME", "/root");
        env.put("USER", "root");
        env.put("TERM", "xterm-256color");
        env.put("LANG", "C.UTF-8");
        env.put("TMPDIR", "/tmp");
        env.put("TZ", TimeZone.getDefault().getID());
        env.put("DEBIAN_FRONTEND", "noninteractive");
        env.put("PATH", "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
        return pb;
    }

    public static void installDebian(Context ctx, StatusListener listener) throws IOException {
        File libDir = new File(ctx.getApplicationInfo().nativeLibraryDir);
        File xzBin = new File(libDir, "libxz.so");
        File prootBin = new File(libDir, "libproot.so");
        if (!prootBin.exists() || !xzBin.exists()) {
            throw new IOException("ملفات proot أو xz غير موجودة داخل التطبيق.");
        }

        File rootfs = getRootfsDir(ctx);
        File archive = new File(ctx.getCacheDir(), "debian-rootfs.tar.xz");
        if (archive.exists()) {
            //noinspection ResultOfMethodCallIgnored
            archive.delete();
        }

        emit(listener, "جاري تحميل صورة Debian ARM64 (~34 ميجابايت)...");
        downloadWithProgress(DEBIAN_ROOTFS_URL, archive, listener);

        emit(listener, "جاري تنظيف المجلد القديم وتحضير الفك...");
        deleteRecursive(rootfs);
        if (!rootfs.mkdirs()) {
            throw new IOException("تعذر إنشاء مجلد بيئة لينكس.");
        }

        emit(listener, "جاري فك ضغط نظام Debian...");
        ProcessBuilder xzPb = new ProcessBuilder(xzBin.getAbsolutePath(), "-dc", archive.getAbsolutePath());
        xzPb.environment().remove("LD_LIBRARY_PATH");
        Process xzProc = xzPb.start();
        try {
            TarExtractor.extract(xzProc.getInputStream(), rootfs, 1, (files, bytes) -> {
                long mb = bytes / (1024 * 1024);
                emit(listener, "جاري فك الملفات: " + files + " ملف (" + mb + " ميجابايت)");
            });
            int xzCode = xzProc.waitFor();
            if (xzCode != 0) {
                throw new IOException("فشل فك ضغط xz بكود: " + xzCode);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("تم إيقاف فك الضغط.");
        } finally {
            xzProc.destroy();
            //noinspection ResultOfMethodCallIgnored
            archive.delete();
        }

        emit(listener, "جاري تهيئة الشبكة ومساحة العمل...");
        configureRootfsBase(ctx, rootfs);

        emit(listener, "جاري تثبيت الباقة الأساسية (bash و git و python3 و pip و curl)...");
        String setupScript =
                "apt-get update && "
                + "apt-get install -y --no-install-recommends "
                + "bash curl ca-certificates git python3 python3-pip python3-venv && "
                + "rm -f /usr/lib/python*/EXTERNALLY-MANAGED && "
                + "apt-get clean && rm -rf /var/lib/apt/lists/*";

        int code = runCommandBlocking(ctx, setupScript, line -> {
            if (line != null && !line.trim().isEmpty()) {
                String trimmed = line.trim();
                if (trimmed.length() > 90) trimmed = trimmed.substring(0, 90);
                emit(listener, "تثبيت الحزم: " + trimmed);
            }
        });
        if (code != 0) {
            throw new IOException("فشل تثبيت الحزم الأساسية في Debian (كود: " + code + ")");
        }

        try (FileWriter fw = new FileWriter(getReadyMarker(ctx))) {
            fw.write("ready\n");
        }
        emit(listener, "تم تثبيت بيئة Debian بنجاح وجاهزة للاستخدام.");
    }

    private static void configureRootfsBase(Context ctx, File rootfs) throws IOException {
        File etcDir = new File(rootfs, "etc");
        //noinspection ResultOfMethodCallIgnored
        etcDir.mkdirs();

        File resolv = new File(etcDir, "resolv.conf");
        //noinspection ResultOfMethodCallIgnored
        resolv.delete();
        try (FileWriter fw = new FileWriter(resolv)) {
            fw.write("nameserver 8.8.8.8\nnameserver 1.1.1.1\n");
        }

        File hosts = new File(etcDir, "hosts");
        if (!hosts.exists()) {
            try (FileWriter fw = new FileWriter(hosts)) {
                fw.write("127.0.0.1 localhost\n::1 localhost\n");
            }
        }

        File workspace = new File(rootfs, "root/workspace");
        //noinspection ResultOfMethodCallIgnored
        workspace.mkdirs();
        File rootGemini = new File(rootfs, "root/.gemini");
        //noinspection ResultOfMethodCallIgnored
        rootGemini.mkdirs();
        getPersistentGeminiDir(ctx);
    }

    public static int runCommandBlocking(Context ctx, String bashCommand, OutputListener out) throws IOException {
        ProcessBuilder pb = buildProotProcess(ctx, "/root/workspace", "/bin/bash", "-lc", bashCommand);
        File devNull = new File("/dev/null");
        if (devNull.exists()) {
            pb.redirectInput(ProcessBuilder.Redirect.from(devNull));
        }
        Process p = pb.start();
        try {
            p.getOutputStream().close();
        } catch (IOException ignored) {
        }
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (out != null) out.onLine(line);
            }
            return p.waitFor();
        } catch (InterruptedException e) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            return -1;
        }
    }

    public static Process startInteractiveCommand(Context ctx, String bashCommand) throws IOException {
        ProcessBuilder pb = buildProotProcess(ctx, "/root/workspace", "/bin/bash", "-lc", bashCommand);
        File devNull = new File("/dev/null");
        if (devNull.exists()) {
            pb.redirectInput(ProcessBuilder.Redirect.from(devNull));
        }
        Process p = pb.start();
        try {
            p.getOutputStream().close();
        } catch (IOException ignored) {
        }
        return p;
    }

    public static String testSdcardAccess(Context ctx) {
        StringBuilder sb = new StringBuilder();
        boolean permGranted = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
        sb.append("إذن كل الملفات: ").append(permGranted ? "ممنوح" : "غير ممنوح").append('\n');

        File sd = Environment.getExternalStorageDirectory();
        String[] javaList = (sd != null && sd.exists()) ? sd.list() : null;
        if (javaList != null) {
            sb.append("قراءة أندرويد لـ ").append(sd.getAbsolutePath())
                    .append(": نجحت (").append(javaList.length).append(" عنصر)\n");
        } else {
            sb.append("قراءة أندرويد لـ /sdcard: فشلت (أعد تشغيل التطبيق بعد تفعيل الإذن)\n");
        }

        if (isInstalled(ctx)) {
            final StringBuilder linuxOut = new StringBuilder();
            try {
                int code = runCommandBlocking(ctx,
                        "cnt=$(ls -A /sdcard 2>&1 | wc -l); "
                                + "sample=$(ls -A /sdcard 2>&1 | head -n 5 | tr '\\n' ', '); "
                                + "echo \"COUNT=$cnt | SAMPLE=$sample\"",
                        line -> {
                            if (linuxOut.length() > 0) linuxOut.append(' ');
                            linuxOut.append(line);
                        });
                sb.append("قراءة Debian داخل proot: كود ").append(code)
                        .append(" -> ").append(linuxOut.toString().trim());
            } catch (IOException e) {
                sb.append("قراءة Debian داخل proot: خطأ ").append(e.getMessage());
            }
        } else {
            sb.append("بيئة Debian غير مثبتة بعد.");
        }
        return sb.toString();
    }

    public static void deleteDebian(Context ctx) {
        deleteRecursive(getRootfsDir(ctx));
    }

    public static long getDiskUsageMb(File dir) {
        if (dir == null || !dir.exists()) return 0;
        return dirSizeBytes(dir) / (1024 * 1024);
    }

    private static long dirSizeBytes(File f) {
        if (f == null || !f.exists()) return 0;
        try {
            // Avoid following symlinks into /sdcard or loops
            if (isSymlink(f)) return 0;
        } catch (IOException ignored) {
            return 0;
        }
        if (f.isFile()) return f.length();
        long sum = 0;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                sum += dirSizeBytes(c);
            }
        }
        return sum;
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        try {
            if (!isSymlink(f) && f.isDirectory()) {
                File[] children = f.listFiles();
                if (children != null) {
                    for (File c : children) {
                        deleteRecursive(c);
                    }
                }
            }
        } catch (IOException ignored) {
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static boolean isSymlink(File f) throws IOException {
        File canonParent = f.getParentFile() == null ? null : f.getParentFile().getCanonicalFile();
        File fileInCanonParent = canonParent == null ? f : new File(canonParent, f.getName());
        return !fileInCanonParent.getCanonicalFile().equals(fileInCanonParent.getAbsoluteFile());
    }

    private static void downloadWithProgress(String urlStr, File dest, StatusListener listener) throws IOException {
        String currentUrl = urlStr;
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) new URL(currentUrl).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "AntigravityMobile/0.2.0");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new IOException("Redirect without Location");
                currentUrl = loc;
                continue;
            }
            if (code != 200) {
                conn.disconnect();
                throw new IOException("فشل التحميل برمز HTTP: " + code);
            }
            break;
        }
        if (conn == null) throw new IOException("تعذر فتح الاتصال.");

        long total = conn.getContentLengthLong();
        try (InputStream is = conn.getInputStream();
             FileOutputStream fos = new FileOutputStream(dest)) {
            byte[] buf = new byte[32768];
            long downloaded = 0;
            int lastPct = -1;
            int n;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n);
                downloaded += n;
                if (total > 0) {
                    int pct = (int) ((downloaded * 100) / total);
                    if (pct != lastPct && (pct % 5 == 0 || pct == 100)) {
                        lastPct = pct;
                        emit(listener, "جاري تحميل صورة Debian: " + pct + "%");
                    }
                }
            }
        } finally {
            conn.disconnect();
        }
    }

    private static void emit(StatusListener listener, String msg) {
        if (listener != null) listener.onStatus(msg);
    }
}
