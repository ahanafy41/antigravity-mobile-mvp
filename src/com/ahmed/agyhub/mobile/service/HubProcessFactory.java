package com.ahmed.agyhub.mobile.service;

import android.content.Context;
import android.os.Environment;
import com.ahmed.agyhub.mobile.LinuxEnv;
import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

public final class HubProcessFactory {
    public static final int PORT_START = 4410;
    public static final int PORT_END = 4430;

    private HubProcessFactory() {}

    public static int findAvailablePort() {
        for (int port = PORT_START; port <= PORT_END; port++) {
            try (ServerSocket ss = new ServerSocket(port, 1, InetAddress.getByName("127.0.0.1"))) {
                ss.setReuseAddress(true); return port;
            } catch (IOException ignored) {}
        }
        return -1;
    }

    public static ProcessBuilder createBuilder(Context ctx, File bin, int port, boolean useDebian) {
        ProcessBuilder pb = useDebian ? buildDebian(ctx, bin, port) : buildNative(ctx, bin, port);
        File devNull = new File("/dev/null");
        if (devNull.exists()) pb.redirectInput(ProcessBuilder.Redirect.from(devNull));
        return pb;
    }

    private static ProcessBuilder buildDebian(Context ctx, File bin, int port) {
        LinuxEnv.ensureRuntimeHelpers(ctx);
        List<String> args = new ArrayList<>();
        args.add(bin.getAbsolutePath()); args.add("--hub"); args.add("--hub-port=" + port);
        args.add("--add-dir"); args.add("/root/workspace"); args.add("--add-dir"); args.add("/sdcard");
        List<File> remDirs = LinuxEnv.getRemovableStorageDirs(ctx);
        for (int i = 0; i < remDirs.size(); i++) {
            args.add("--add-dir"); args.add((i == 0) ? "/ext_sd" : ("/ext_sd" + (i + 1)));
            args.add("--add-dir"); args.add(remDirs.get(i).getAbsolutePath());
        }
        ProcessBuilder pb = LinuxEnv.buildProotProcess(ctx, "/root/workspace", args.toArray(new String[0]));
        pb.environment().put("AGY_ENABLE_HUB", "1");
        pb.environment().put("NODE_OPTIONS", com.ahmed.agyhub.mobile.core.LinuxEnvConfigDefaults.NODE_OPTIONS_VALUE);
        return pb;
    }

    private static ProcessBuilder buildNative(Context ctx, File bin, int port) {
        File homeDir = ctx.getFilesDir(); File binDir = new File(homeDir, "bin");
        if (!binDir.exists()) binDir.mkdirs();
        File sdcard = Environment.getExternalStorageDirectory();
        ProcessBuilder pb = (sdcard != null && sdcard.exists())
                ? new ProcessBuilder(bin.getAbsolutePath(), "--hub", "--hub-port=" + port, "--add-dir", sdcard.getAbsolutePath())
                : new ProcessBuilder(bin.getAbsolutePath(), "--hub", "--hub-port=" + port);
        pb.directory(homeDir); pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        env.put("HOME", homeDir.getAbsolutePath()); env.put("TMPDIR", ctx.getCacheDir().getAbsolutePath());
        env.put("USER", "android"); env.put("TZ", TimeZone.getDefault().getID());
        env.put("AGY_ENABLE_HUB", "1");
        env.put("NODE_OPTIONS", com.ahmed.agyhub.mobile.core.LinuxEnvConfigDefaults.NODE_OPTIONS_VALUE);
        env.put("PATH", binDir.getAbsolutePath() + ":/system/bin:/vendor/bin");
        return pb;
    }

    public static boolean isAlive(Process p) {
        if (p == null) return false;
        try { p.exitValue(); return false; } catch (IllegalThreadStateException e) { return true; }
    }

    public static void destroyQuietly(Process p) {
        if (p == null) return;
        p.destroy();
        try { Thread.sleep(150); } catch (InterruptedException ignored) {}
        if (isAlive(p)) p.destroyForcibly();
    }
}
