package com.ahmed.agyhub.mobile.linux;

import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Standard directory and marker path helpers for the Debian proot environment.
 */
public final class LinuxPaths {

    private LinuxPaths() {}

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
        try { Os.chmod(d.getAbsolutePath(), 0700); } catch (ErrnoException ignored) {}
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

    public static File getLinuxShmDir(Context ctx) {
        File d = new File(getLinuxTmpDir(ctx), com.ahmed.agyhub.mobile.core.LinuxEnvConfigDefaults.SHM_SUBDIR);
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
        } catch (IOException ignored) {}
        try { Os.chmod(envFile.getAbsolutePath(), 0600); } catch (ErrnoException ignored) {}
    }
}
