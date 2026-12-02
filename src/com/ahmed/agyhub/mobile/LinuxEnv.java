package com.ahmed.agyhub.mobile;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.system.ErrnoException;
import android.system.Os;

import com.ahmed.agyhub.mobile.core.SetupProgressFormatter;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public final class LinuxEnv {

    public static final String DEBIAN_ROOTFS_URL =
            "https://github.com/termux/proot-distro/releases/download/v4.29.0/debian-trixie-aarch64-pd-v4.29.0.tar.xz";

    public static final String ESSENTIAL_APT_PACKAGES =
            "bash curl ca-certificates git python3 tmux openssh-client jq unzip";

    public static final String PACK_NODE_PACKAGES = "nodejs npm";
    public static final String PACK_MEDIA_PYTHON_PACKAGES = "python3-pip python3-venv ffmpeg";
    public static final String PACK_BUILD_DB_PACKAGES = "build-essential sqlite3";

    public static final String CORE_APT_PACKAGES =
            ESSENTIAL_APT_PACKAGES + " " + PACK_NODE_PACKAGES + " "
                    + PACK_MEDIA_PYTHON_PACKAGES + " " + PACK_BUILD_DB_PACKAGES;

    public interface ProgressListener {
        void onProgress(int percent, String headline, boolean announce);
        void onDetailLog(String rawLine);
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

    public static File getPersistentSshDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), ".ssh");
        if (!d.exists()) {
            //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        }
        try {
            Os.chmod(d.getAbsolutePath(), 0700);
        } catch (ErrnoException ignored) {
        }
        return d;
    }

    public static File getLinuxTmpDir(Context ctx) {
        File d = new File(ctx.getCacheDir(), "linux-tmp");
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

    public static void writeBridgeEnvFile(Context ctx, int bridgePort, String token) {
        File envFile = new File(getLinuxTmpDir(ctx), ".agy_bridge_env");
        try (FileWriter fw = new FileWriter(envFile)) {
            fw.write("AGY_BRIDGE_PORT=" + bridgePort + "\n");
            fw.write("AGY_BRIDGE_TOKEN=" + token + "\n");
        } catch (IOException ignored) {
        }
        try {
            Os.chmod(envFile.getAbsolutePath(), 0600);
        } catch (ErrnoException ignored) {
        }
    }

    public static void ensureRuntimeHelpers(Context ctx) {
        File rootfs = getRootfsDir(ctx);
        if (!rootfs.exists()) return;
        try {
            configureRootfsBase(ctx, rootfs);
        } catch (IOException ignored) {
        }
    }

    public static List<File> getRemovableStorageDirs(Context ctx) {
        Set<String> seen = new LinkedHashSet<>();
        List<File> result = new ArrayList<>();
        File primary = Environment.getExternalStorageDirectory();
        String primaryPath = primary != null ? primary.getAbsolutePath() : "/storage/emulated/0";

        if (Build.VERSION.SDK_INT >= 30) {
            try {
                StorageManager sm = (StorageManager) ctx.getSystemService(Context.STORAGE_SERVICE);
                if (sm != null) {
                    for (StorageVolume vol : sm.getStorageVolumes()) {
                        if (vol == null || vol.isPrimary()) continue;
                        File d = vol.getDirectory();
                        if (d != null && d.exists() && !d.getAbsolutePath().equals(primaryPath)) {
                            if (seen.add(d.getAbsolutePath())) {
                                result.add(d);
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }

        try {
            File[] extAppDirs = ctx.getExternalFilesDirs(null);
            if (extAppDirs != null) {
                for (File f : extAppDirs) {
                    if (f == null) continue;
                    String p = f.getAbsolutePath();
                    int idx = p.indexOf("/Android/data/");
                    if (idx > 0) {
                        String rootPath = p.substring(0, idx);
                        if (!rootPath.equals(primaryPath)) {
                            File d = new File(rootPath);
                            if (d.exists() && seen.add(d.getAbsolutePath())) {
                                result.add(d);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public static ProcessBuilder buildProotProcess(Context ctx, String cwdInLinux, String... command) {
        String libDir = ctx.getApplicationInfo().nativeLibraryDir;
        File prootBin = new File(libDir, "libproot.so");
        File loader = new File(libDir, "libproot_loader.so");
        File loader32 = new File(libDir, "libproot_loader32.so");
        File rootfs = getRootfsDir(ctx);
        File prootTmp = new File(ctx.getCacheDir(), "proot-tmp");
        File linuxTmp = getLinuxTmpDir(ctx);
        File geminiDir = getPersistentGeminiDir(ctx);
        File sshDir = getPersistentSshDir(ctx);
        File workspace = new File(rootfs, "root/workspace");
        File rootSsh = new File(rootfs, "root/.ssh");

        //noinspection ResultOfMethodCallIgnored
        prootTmp.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        workspace.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        rootSsh.mkdirs();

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
        args.add(sshDir.getAbsolutePath() + ":/root/.ssh");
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

        List<File> removableDirs = getRemovableStorageDirs(ctx);
        for (int i = 0; i < removableDirs.size(); i++) {
            File rem = removableDirs.get(i);
            String remPath = rem.getAbsolutePath();
            String relTarget = remPath.startsWith("/") ? remPath.substring(1) : remPath;
            File mntExact = new File(rootfs, relTarget);
            //noinspection ResultOfMethodCallIgnored
            mntExact.mkdirs();
            args.add("-b");
            args.add(remPath + ":" + remPath);

            String shortMount = (i == 0) ? "/ext_sd" : ("/ext_sd" + (i + 1));
            File mntShort = new File(rootfs, shortMount.substring(1));
            //noinspection ResultOfMethodCallIgnored
            mntShort.mkdirs();
            args.add("-b");
            args.add(remPath + ":" + shortMount);

            if (i == 0) {
                File wsExtLink = new File(workspace, "ext_sd");
                if (!wsExtLink.exists()) {
                    try {
                        Os.symlink("/ext_sd", wsExtLink.getAbsolutePath());
                    } catch (ErrnoException ignored) {
                    }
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

    public static void installDebian(Context ctx, ProgressListener listener) throws IOException {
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

        emitProgress(listener, 5, "الخطوة 1 من 4: جاري تحميل نواة لينكس الخفيفة (~35 ميجابايت)...", true);
        downloadWithProgress(DEBIAN_ROOTFS_URL, archive, listener);

        emitProgress(listener, 38, "الخطوة 2 من 4: جاري فك وتجهيز ملفات النظام، ثواني قليلة...", true);
        deleteRecursive(rootfs);
        if (!rootfs.mkdirs()) {
            throw new IOException("تعذر إنشاء مجلد بيئة لينكس.");
        }

        ProcessBuilder xzPb = new ProcessBuilder(xzBin.getAbsolutePath(), "-dc", archive.getAbsolutePath());
        xzPb.environment().remove("LD_LIBRARY_PATH");
        Process xzProc = xzPb.start();
        final boolean[] halfwayEmitted = {false};
        try {
            TarExtractor.extract(xzProc.getInputStream(), rootfs, 1, (files, bytes) -> {
                if (!halfwayEmitted[0] && files >= 1800) {
                    halfwayEmitted[0] = true;
                    emitProgress(listener, 48, "الخطوة 2 من 4: قطعنا نصف الطريق في تجهيز الملفات...", true);
                }
                emitLog(listener, "فك ملفات Debian: " + files + " ملف (" + (bytes / (1024 * 1024)) + " ميجابايت)");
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

        emitProgress(listener, 55, "الخطوة 3 من 4: جاري تهيئة مساحة العمل وجسر أندرويد...", true);
        configureRootfsBase(ctx, rootfs);

        String setupScript = buildEssentialInstallCommand()
                + " && if [ ! -f /root/.ssh/id_ed25519 ]; then "
                + "mkdir -p /root/.ssh && chmod 700 /root/.ssh && "
                + "ssh-keygen -t ed25519 -N '' -C 'nexus-shell' -f /root/.ssh/id_ed25519; fi";

        final String[] lastStage = {""};
        int code = runCommandBlocking(ctx, setupScript, line -> {
            if (line == null || line.trim().isEmpty()) return;
            emitLog(listener, line);
            SetupProgressFormatter.AptStage stage = SetupProgressFormatter.mapAptLineToStage(line);
            if (stage != null && !stage.key.equals(lastStage[0])) {
                lastStage[0] = stage.key;
                emitProgress(listener, stage.percent, stage.message, true);
            }
        });
        if (code != 0) {
            throw new IOException("فشل تثبيت الأدوات الأساسية في Debian (كود: " + code + ")");
        }

        try (FileWriter fw = new FileWriter(getReadyMarker(ctx))) {
            fw.write("ready-v0.6.1\n");
        }
        emitProgress(listener, 100, "الخطوة 4 من 4: اكتمل التجهيز السريع بنجاح! جاري فتح Nexus Shell...", true);
    }

    public static String buildEssentialInstallCommand() {
        return "apt-get update && "
                + "apt-get install -y --no-install-recommends " + ESSENTIAL_APT_PACKAGES + " && "
                + "apt-get clean && rm -rf /var/lib/apt/lists/*";
    }

    public static String buildNodePackInstallCommand() {
        return "apt-get update && "
                + "apt-get install -y --no-install-recommends " + PACK_NODE_PACKAGES + " && "
                + "apt-get clean && rm -rf /var/lib/apt/lists/* && "
                + "echo 'تم تثبيت باقة Node.js و npm بنجاح.'";
    }

    public static String buildMediaPythonPackInstallCommand() {
        return "apt-get update && "
                + "apt-get install -y --no-install-recommends " + PACK_MEDIA_PYTHON_PACKAGES + " && "
                + "rm -f /usr/lib/python*/EXTERNALLY-MANAGED && "
                + "(command -v yt-dlp >/dev/null 2>&1 || pip install --no-cache-dir yt-dlp) && "
                + "apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip && "
                + "echo 'تم تثبيت باقة الميديا و Python (pip, venv, FFmpeg, yt-dlp) بنجاح.'";
    }

    public static String buildBuildDbPackInstallCommand() {
        return "apt-get update && "
                + "apt-get install -y --no-install-recommends " + PACK_BUILD_DB_PACKAGES + " && "
                + "apt-get clean && rm -rf /var/lib/apt/lists/* && "
                + "echo 'تم تثبيت باقة المترجمات وقواعد البيانات (GCC/Make, SQLite3) بنجاح.'";
    }

    public static String buildFullToolkitInstallCommand() {
        return "apt-get update && "
                + "apt-get install -y --no-install-recommends " + CORE_APT_PACKAGES + " && "
                + "rm -f /usr/lib/python*/EXTERNALLY-MANAGED && "
                + "(command -v yt-dlp >/dev/null 2>&1 || pip install --no-cache-dir yt-dlp) && "
                + "apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip";
    }

    public static String checkCoreToolkit(Context ctx) {
        if (!isInstalled(ctx)) {
            return "بيئة Debian غير مثبتة بعد.";
        }
        String checkCmd = "for t in node npm python3 pip git tmux ssh sqlite3 jq unzip ffmpeg gcc make yt-dlp agy-android; do "
                + "if command -v \"$t\" >/dev/null 2>&1; then "
                + "echo \"[موجود] $t: $(command -v $t)\"; "
                + "else echo \"[ناقص] $t\"; fi; done";
        StringBuilder sb = new StringBuilder();
        try {
            runCommandBlocking(ctx, checkCmd, line -> sb.append(line).append('\n'));
        } catch (IOException e) {
            return "تعذر فحص الأدوات: " + e.getMessage();
        }
        return sb.toString().trim();
    }

    public static String generateSshKeyIfMissing(Context ctx) {
        if (!isInstalled(ctx)) {
            return "يرجى تثبيت بيئة Debian أولاً.";
        }
        String cmd = "mkdir -p /root/.ssh && chmod 700 /root/.ssh && "
                + "if [ -f /root/.ssh/id_ed25519 ]; then "
                + "echo 'المفتاح موجود بالفعل: /root/.ssh/id_ed25519'; "
                + "else ssh-keygen -t ed25519 -N '' -C 'antigravity-mobile' -f /root/.ssh/id_ed25519 && "
                + "chmod 600 /root/.ssh/id_ed25519 && echo 'تم توليد مفتاح ed25519 جديد بنجاح.'; fi";
        StringBuilder sb = new StringBuilder();
        try {
            runCommandBlocking(ctx, cmd, line -> sb.append(line).append('\n'));
        } catch (IOException e) {
            return "خطأ في توليد المفتاح: " + e.getMessage();
        }
        return sb.toString().trim();
    }

    public static String readPublicSshKey(Context ctx) {
        File pub = new File(getPersistentSshDir(ctx), "id_ed25519.pub");
        if (!pub.exists()) {
            return null;
        }
        try (FileInputStream fis = new FileInputStream(pub);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[2048];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return null;
        }
    }

    public static void addVpsHostConfig(Context ctx, String alias, String host, String user, int port)
            throws IOException {
        File cfg = new File(getPersistentSshDir(ctx), "config");
        String block = "\nHost " + alias.trim() + "\n"
                + "    HostName " + host.trim() + "\n"
                + "    User " + user.trim() + "\n"
                + "    Port " + port + "\n"
                + "    IdentityFile /root/.ssh/id_ed25519\n"
                + "    ServerAliveInterval 60\n";
        try (FileOutputStream fos = new FileOutputStream(cfg, true)) {
            fos.write(block.getBytes(StandardCharsets.UTF_8));
        }
        try {
            Os.chmod(cfg.getAbsolutePath(), 0600);
        } catch (ErrnoException ignored) {
        }
    }

    public static String readSshConfig(Context ctx) {
        File cfg = new File(getPersistentSshDir(ctx), "config");
        if (!cfg.exists()) return "لا توجد اختصارات VPS محفوظة بعد.";
        try (FileInputStream fis = new FileInputStream(cfg);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            String txt = new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
            return txt.isEmpty() ? "لا توجد اختصارات VPS محفوظة بعد." : txt;
        } catch (IOException e) {
            return "تعذر قراءة ملف إعدادات SSH: " + e.getMessage();
        }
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

        File rootDir = new File(rootfs, "root");
        File workspace = new File(rootDir, "workspace");
        //noinspection ResultOfMethodCallIgnored
        workspace.mkdirs();
        File rootGemini = new File(rootDir, ".gemini");
        //noinspection ResultOfMethodCallIgnored
        rootGemini.mkdirs();
        File rootSsh = new File(rootDir, ".ssh");
        //noinspection ResultOfMethodCallIgnored
        rootSsh.mkdirs();
        getPersistentGeminiDir(ctx);
        getPersistentSshDir(ctx);

        File bashrc = new File(rootDir, ".bashrc");
        try (FileWriter fw = new FileWriter(bashrc)) {
            fw.write("export LANG=C.UTF-8\n");
            fw.write("export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin\n");
            fw.write("export WORKSPACE=/root/workspace\n");
            fw.write("if [ \"$PWD\" = \"/root\" ] && [ -d /root/workspace ]; then cd /root/workspace; fi\n");
        }

        File tmuxConf = new File(rootDir, ".tmux.conf");
        if (!tmuxConf.exists()) {
            try (FileWriter fw = new FileWriter(tmuxConf)) {
                fw.write("set -g default-terminal \"screen-256color\"\n");
                fw.write("set -g history-limit 10000\n");
                fw.write("set -g mouse off\n");
                fw.write("set -g status-left \"[AGY] \"\n");
            }
        }

        // Install lightweight agy-android CLI bridge inside /usr/local/bin/agy-android
        File localBin = new File(rootfs, "usr/local/bin");
        //noinspection ResultOfMethodCallIgnored
        localBin.mkdirs();
        File cliFile = new File(localBin, "agy-android");
        try (FileWriter fw = new FileWriter(cliFile)) {
            fw.write("#!/bin/sh\n");
            fw.write("set -e\n");
            fw.write("if [ ! -f /tmp/.agy_bridge_env ]; then echo 'Android Bridge env not ready' >&2; exit 1; fi\n");
            fw.write(". /tmp/.agy_bridge_env\n");
            fw.write("BASE=\"http://127.0.0.1:${AGY_BRIDGE_PORT}\"\n");
            fw.write("AUTH=\"Authorization: Bearer ${AGY_BRIDGE_TOKEN}\"\n");
            fw.write("CMD=\"${1:-help}\"\n");
            fw.write("case \"$CMD\" in\n");
            fw.write("  battery) curl -sS -H \"$AUTH\" \"$BASE/api/battery\"; echo ;;\n");
            fw.write("  network) curl -sS -H \"$AUTH\" \"$BASE/api/network\"; echo ;;\n");
            fw.write("  clip-get) curl -sS -H \"$AUTH\" \"$BASE/api/clipboard\"; echo ;;\n");
            fw.write("  clip-set) shift; TXT=\"$*\"; PAYLOAD=$(python3 -c 'import json,sys; print(json.dumps({\"text\": sys.argv[1]}))' \"$TXT\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$PAYLOAD\" \"$BASE/api/clipboard\"; echo ;;\n");
            fw.write("  notify) TITLE=\"${2:-Antigravity}\"; MSG=\"${3:-Done}\"; PAYLOAD=$(python3 -c 'import json,sys; print(json.dumps({\"title\": sys.argv[1], \"message\": sys.argv[2]}))' \"$TITLE\" \"$MSG\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$PAYLOAD\" \"$BASE/api/notify\"; echo ;;\n");
            fw.write("  open) TARGET=\"${2:-}\"; PAYLOAD=$(python3 -c 'import json,sys; print(json.dumps({\"target\": sys.argv[1]}))' \"$TARGET\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$PAYLOAD\" \"$BASE/api/open\"; echo ;;\n");
            fw.write("  torch) VAL=\"${2:-on}\"; [ \"$VAL\" = \"off\" ] || [ \"$VAL\" = \"false\" ] && B=false || B=true; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"{\\\"enabled\\\":$B}\" \"$BASE/api/torch\"; echo ;;\n");
            fw.write("  vibrate) DUR=\"${2:-300}\"; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"{\\\"duration_ms\\\":$DUR}\" \"$BASE/api/vibrate\"; echo ;;\n");
            fw.write("  location) curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d '{}' \"$BASE/api/location\"; echo ;;\n");
            fw.write("  volume) S=\"${2:-all}\"; P=\"${3:-}\"; if [ -n \"$P\" ]; then D=\"{\\\"stream\\\":\\\"$S\\\",\\\"percent\\\":$P}\"; else D=\"{\\\"stream\\\":\\\"$S\\\"}\"; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/volume\"; echo ;;\n");
            fw.write("  tts) shift; TXT=\"$*\"; PAYLOAD=$(python3 -c 'import json,sys; print(json.dumps({\"text\": sys.argv[1]}))' \"$TXT\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$PAYLOAD\" \"$BASE/api/tts\"; echo ;;\n");
            fw.write("  wakelock) VAL=\"${2:-}\"; if [ -z \"$VAL\" ]; then D='{}'; elif [ \"$VAL\" = \"off\" ] || [ \"$VAL\" = \"false\" ]; then D='{\"enabled\":false}'; else D='{\"enabled\":true}'; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/wakelock\"; echo ;;\n");
            fw.write("  toast) shift; TXT=\"$*\"; PAYLOAD=$(python3 -c 'import json,sys; print(json.dumps({\"message\": sys.argv[1]}))' \"$TXT\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$PAYLOAD\" \"$BASE/api/toast\"; echo ;;\n");
            fw.write("  sensors) curl -sS -H \"$AUTH\" \"$BASE/api/sensors\"; echo ;;\n");
            fw.write("  sensor) S=\"${2:-accelerometer}\"; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"{\\\"sensor\\\":\\\"$S\\\"}\" \"$BASE/api/sensor\"; echo ;;\n");
            fw.write("  mic) ACT=\"${2:-status}\"; OUT=\"${3:-}\"; if [ -n \"$OUT\" ]; then D=\"{\\\"action\\\":\\\"$ACT\\\",\\\"output_path\\\":\\\"$OUT\\\"}\"; else D=\"{\\\"action\\\":\\\"$ACT\\\"}\"; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/mic\"; echo ;;\n");
            fw.write("  brightness) V=\"${2:-}\"; if [ -z \"$V\" ]; then D='{}'; elif [ \"$V\" = \"auto\" ]; then D='{\"mode\":\"auto\"}'; else D=\"{\\\"percent\\\":$V}\"; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/brightness\"; echo ;;\n");
            fw.write("  photo) F=\"${2:-back}\"; OUT=\"${3:-}\"; if [ -n \"$OUT\" ]; then D=\"{\\\"facing\\\":\\\"$F\\\",\\\"output_path\\\":\\\"$OUT\\\"}\"; else D=\"{\\\"facing\\\":\\\"$F\\\"}\"; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/photo\"; echo ;;\n");
            fw.write("  wifi-info) curl -sS -H \"$AUTH\" \"$BASE/api/wifi/info\"; echo ;;\n");
            fw.write("  wifi-scan) curl -sS -H \"$AUTH\" \"$BASE/api/wifi/scan\"; echo ;;\n");
            fw.write("  dialog) TYPE=\"${2:-confirm}\"; TITLE=\"${3:-Nexus Shell}\"; MSG=\"${4:-}\"; PAYLOAD=$(python3 -c 'import json,sys; print(json.dumps({\"type\": sys.argv[1], \"title\": sys.argv[2], \"message\": sys.argv[3]}))' \"$TYPE\" \"$TITLE\" \"$MSG\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$PAYLOAD\" \"$BASE/api/dialog\"; echo ;;\n");
            fw.write("  apps) Q=\"${2:-}\"; PAYLOAD=$(python3 -c 'import json,sys; print(json.dumps({\"query\": sys.argv[1]}))' \"$Q\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$PAYLOAD\" \"$BASE/api/apps\"; echo ;;\n");
            fw.write("  launch) PKG=\"${2:-}\"; PAYLOAD=$(python3 -c 'import json,sys; print(json.dumps({\"package_name\": sys.argv[1]}))' \"$PKG\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$PAYLOAD\" \"$BASE/api/apps/launch\"; echo ;;\n");
            fw.write("  *) echo 'Usage: agy-android {battery|network|clip-get|clip-set|notify|open|torch|vibrate|location|volume|tts|wakelock|toast|sensors|sensor|mic|brightness|photo|wifi-info|wifi-scan|dialog|apps|launch}' ;;\n");
            fw.write("esac\n");
        }
        try {
            Os.chmod(cliFile.getAbsolutePath(), 0755);
        } catch (ErrnoException ignored) {
        }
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

        List<File> remDirs = getRemovableStorageDirs(ctx);
        if (remDirs.isEmpty()) {
            sb.append("كارت الميموري الخارجي: لم يتم اكتشاف كارت خارجي.\n");
        } else {
            for (File rem : remDirs) {
                String[] rList = rem.list();
                sb.append("كارت الميموري (").append(rem.getAbsolutePath()).append("): ")
                        .append(rList != null ? ("مقروء (" + rList.length + " عنصر)") : "غير مقروء")
                        .append('\n');
            }
        }

        if (isInstalled(ctx)) {
            final StringBuilder linuxOut = new StringBuilder();
            try {
                int code = runCommandBlocking(ctx,
                        "cnt=$(ls -A /sdcard 2>&1 | wc -l); "
                                + "if touch /sdcard/.agy_rw_probe 2>/dev/null; then rm -f /sdcard/.agy_rw_probe; sdrw=RW; else sdrw=RO; fi; "
                                + "echo \"SDCARD=$cnt($sdrw)\"; "
                                + "if [ -d /ext_sd ]; then "
                                + "ecnt=$(ls -A /ext_sd 2>&1 | wc -l); "
                                + "if touch /ext_sd/.agy_rw_probe 2>/dev/null; then rm -f /ext_sd/.agy_rw_probe; erw=RW; else erw=RO; fi; "
                                + "echo \"EXT_SD=$ecnt($erw)\"; fi",
                        line -> {
                            if (linuxOut.length() > 0) linuxOut.append(" | ");
                            linuxOut.append(line);
                        });
                sb.append("داخل Debian proot: كود ").append(code)
                        .append(" -> ").append(linuxOut.toString().trim());
            } catch (IOException e) {
                sb.append("داخل Debian proot: خطأ ").append(e.getMessage());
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

    private static void downloadWithProgress(String urlStr, File dest, ProgressListener listener) throws IOException {
        String currentUrl = urlStr;
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) new URL(currentUrl).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "NexusShell/0.6.1");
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
            int lastBucket = 0;
            int n;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n);
                downloaded += n;
                if (total > 0) {
                    int pct = (int) ((downloaded * 100) / total);
                    int bucket = SetupProgressFormatter.downloadBucket(pct);
                    if (bucket > lastBucket) {
                        lastBucket = bucket;
                        int overall = SetupProgressFormatter.overallDownloadPercent(bucket);
                        emitProgress(listener, overall,
                                "الخطوة 1 من 4: تم تحميل " + bucket + "% من نواة النظام.", true);
                    }
                }
            }
        } finally {
            conn.disconnect();
        }
    }

    private static void emitProgress(ProgressListener listener, int percent, String headline, boolean announce) {
        if (listener != null) listener.onProgress(percent, headline, announce);
    }

    private static void emitLog(ProgressListener listener, String rawLine) {
        if (listener != null) listener.onDetailLog(rawLine);
    }
}
