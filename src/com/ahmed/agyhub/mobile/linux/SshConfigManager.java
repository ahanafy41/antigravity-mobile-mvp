package com.ahmed.agyhub.mobile.linux;

import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Checks installed Linux tools and manages persistent SSH keys & ~/.ssh/config.
 */
public final class SshConfigManager {

    private SshConfigManager() {}

    public static String checkCoreToolkit(Context ctx) {
        if (!LinuxPaths.isInstalled(ctx)) return "بيئة Debian غير مثبتة بعد.";
        String cmd = "for t in node npm python3 pip git tmux ssh sqlite3 jq unzip ffmpeg gcc make yt-dlp agy-android; do "
                + "if command -v \"$t\" >/dev/null 2>&1; then echo \"[موجود] $t: $(command -v $t)\"; "
                + "else echo \"[ناقص] $t\"; fi; done";
        StringBuilder sb = new StringBuilder();
        try {
            ProotProcessFactory.runCommandBlocking(ctx, cmd, line -> sb.append(line).append('\n'));
        } catch (IOException e) {
            return "تعذر فحص الأدوات: " + e.getMessage();
        }
        return sb.toString().trim();
    }

    public static String generateSshKeyIfMissing(Context ctx) {
        if (!LinuxPaths.isInstalled(ctx)) return "يرجى تثبيت بيئة Debian أولاً.";
        String cmd = "mkdir -p /root/.ssh && chmod 700 /root/.ssh && "
                + "if [ -f /root/.ssh/id_ed25519 ]; then echo 'المفتاح موجود بالفعل: /root/.ssh/id_ed25519'; "
                + "else ssh-keygen -t ed25519 -N '' -C 'antigravity-mobile' -f /root/.ssh/id_ed25519 && "
                + "chmod 600 /root/.ssh/id_ed25519 && echo 'تم توليد مفتاح ed25519 جديد بنجاح.'; fi";
        StringBuilder sb = new StringBuilder();
        try {
            ProotProcessFactory.runCommandBlocking(ctx, cmd, line -> sb.append(line).append('\n'));
        } catch (IOException e) {
            return "خطأ في توليد المفتاح: " + e.getMessage();
        }
        return sb.toString().trim();
    }

    public static String readPublicSshKey(Context ctx) {
        return readSmallText(new File(LinuxPaths.getPersistentSshDir(ctx), "id_ed25519.pub"));
    }

    public static void addVpsHostConfig(Context ctx, String alias, String host, String user, int port)
            throws IOException {
        File cfg = new File(LinuxPaths.getPersistentSshDir(ctx), "config");
        String block = "\nHost " + alias.trim() + "\n"
                + "    HostName " + host.trim() + "\n"
                + "    User " + user.trim() + "\n"
                + "    Port " + port + "\n"
                + "    IdentityFile /root/.ssh/id_ed25519\n"
                + "    ServerAliveInterval 60\n";
        try (FileOutputStream fos = new FileOutputStream(cfg, true)) {
            fos.write(block.getBytes(StandardCharsets.UTF_8));
        }
        try { Os.chmod(cfg.getAbsolutePath(), 0600); } catch (ErrnoException ignored) {}
    }

    public static String readSshConfig(Context ctx) {
        String txt = readSmallText(new File(LinuxPaths.getPersistentSshDir(ctx), "config"));
        return (txt == null || txt.isEmpty()) ? "لا توجد اختصارات VPS محفوظة بعد." : txt;
    }

    private static String readSmallText(File f) {
        if (!f.exists()) return null;
        try (FileInputStream fis = new FileInputStream(f); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return null;
        }
    }
}
