package com.ahmed.agyhub.mobile;

import android.content.Context;

import com.ahmed.agyhub.mobile.linux.DebianInstaller;
import com.ahmed.agyhub.mobile.linux.LinuxFsUtils;
import com.ahmed.agyhub.mobile.linux.LinuxPaths;
import com.ahmed.agyhub.mobile.linux.ProotProcessFactory;
import com.ahmed.agyhub.mobile.linux.RemovableStorageFinder;
import com.ahmed.agyhub.mobile.linux.RootfsConfigWriter;
import com.ahmed.agyhub.mobile.linux.SshConfigManager;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Thin facade delegating Debian proot, storage, and SSH operations to linux/* (< 100 lines).
 */
public final class LinuxEnv {

    public interface ProgressListener {
        void onProgress(int percent, String headline, boolean announce);
        void onDetailLog(String rawLine);
    }

    public interface OutputListener {
        void onLine(String line);
    }

    private LinuxEnv() {}

    public static File getRootfsDir(Context ctx) { return LinuxPaths.getRootfsDir(ctx); }
    public static File getPersistentGeminiDir(Context ctx) { return LinuxPaths.getPersistentGeminiDir(ctx); }
    public static boolean isInstalled(Context ctx) { return LinuxPaths.isInstalled(ctx); }
    public static boolean hasProotBinary(Context ctx) { return LinuxPaths.hasProotBinary(ctx); }
    public static void writeBridgeEnvFile(Context ctx, int port, String token) { LinuxPaths.writeBridgeEnvFile(ctx, port, token); }
    public static List<File> getRemovableStorageDirs(Context ctx) { return RemovableStorageFinder.getRemovableStorageDirs(ctx); }
    public static String testSdcardAccess(Context ctx) { return RemovableStorageFinder.testSdcardAccess(ctx); }
    public static long getDiskUsageMb(File dir) { return LinuxFsUtils.getDiskUsageMb(dir); }
    public static void deleteDebian(Context ctx) { LinuxFsUtils.deleteRecursive(LinuxPaths.getRootfsDir(ctx)); }

    public static void ensureRuntimeHelpers(Context ctx) {
        File rootfs = LinuxPaths.getRootfsDir(ctx);
        if (rootfs.exists()) {
            try { RootfsConfigWriter.configureBase(ctx, rootfs); } catch (IOException ignored) {}
        }
    }

    public static ProcessBuilder buildProotProcess(Context ctx, String cwd, String... cmd) {
        return ProotProcessFactory.buildProotProcess(ctx, cwd, cmd);
    }

    public static int runCommandBlocking(Context ctx, String cmd, OutputListener out) throws IOException {
        return ProotProcessFactory.runCommandBlocking(ctx, cmd, out);
    }

    public static Process startInteractiveCommand(Context ctx, String cmd) throws IOException {
        return ProotProcessFactory.startInteractiveCommand(ctx, cmd);
    }

    public static void installDebian(Context ctx, ProgressListener l) throws IOException {
        DebianInstaller.install(ctx, l);
    }

    public static String buildNodePackInstallCommand() { return DebianInstaller.buildNodeCmd(); }
    public static String buildMediaPythonPackInstallCommand() { return DebianInstaller.buildMediaCmd(); }
    public static String buildBuildDbPackInstallCommand() { return DebianInstaller.buildBuildCmd(); }
    public static String buildFullToolkitInstallCommand() { return DebianInstaller.buildFullCmd(); }

    public static String checkCoreToolkit(Context ctx) { return SshConfigManager.checkCoreToolkit(ctx); }
    public static String generateSshKeyIfMissing(Context ctx) { return SshConfigManager.generateSshKeyIfMissing(ctx); }
    public static String readPublicSshKey(Context ctx) { return SshConfigManager.readPublicSshKey(ctx); }
    public static String readSshConfig(Context ctx) { return SshConfigManager.readSshConfig(ctx); }

    public static void addVpsHostConfig(Context ctx, String alias, String host, String user, int port)
            throws IOException {
        SshConfigManager.addVpsHostConfig(ctx, alias, host, user, port);
    }
}
