package com.ahmed.agyhub.mobile.desktop;

import android.content.Context;
import android.content.SharedPreferences;
import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.core.DesktopReleaseParser;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;

/**
 * Persists user selection between CLI Hub and Official Google Desktop Engine,
 * and inspects local installation and CPU dotprod support.
 */
public final class DesktopEnginePrefs {

    public static final String MODE_CLI = "cli";
    public static final String MODE_DESKTOP = "desktop";
    public static final String LINUX_DESKTOP_DIR = "/opt/antigravity-desktop";
    public static final String LINUX_LS_PATH = LINUX_DESKTOP_DIR + "/language_server";

    private static final String PREFS = "agy_desktop_engine_prefs";
    private static final String KEY_MODE = "engine_mode";
    private static final String KEY_VERSION = "desktop_version";

    private DesktopEnginePrefs() {}

    public static String getEngineMode(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return sp.getString(KEY_MODE, MODE_CLI);
    }

    public static boolean isDesktopMode(Context ctx) {
        return MODE_DESKTOP.equals(getEngineMode(ctx));
    }

    public static void setEngineMode(Context ctx, String mode) {
        String safe = MODE_DESKTOP.equals(mode) ? MODE_DESKTOP : MODE_CLI;
        ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_MODE, safe).apply();
    }

    public static String getInstalledVersion(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return sp.getString(KEY_VERSION, "");
    }

    public static void setInstalledVersion(Context ctx, String version) {
        ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_VERSION, version == null ? "" : version.trim()).apply();
    }

    public static File getHostBinaryFile(Context ctx) {
        return new File(LinuxEnv.getRootfsDir(ctx), "opt/antigravity-desktop/language_server");
    }

    public static boolean isDesktopInstalled(Context ctx) {
        File bin = getHostBinaryFile(ctx);
        return bin.isFile() && bin.length() > 10_000_000L;
    }

    public static boolean hasQemuAarch64(Context ctx) {
        return new File(LinuxEnv.getRootfsDir(ctx), "usr/bin/qemu-aarch64").isFile();
    }

    public static boolean deviceSupportsDotprod() {
        try (FileInputStream fis = new FileInputStream("/proc/cpuinfo")) {
            byte[] buf = new byte[8192];
            int n = fis.read(buf);
            if (n <= 0) return false;
            return DesktopReleaseParser.cpuSupportsDotprod(new String(buf, 0, n, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }
}
