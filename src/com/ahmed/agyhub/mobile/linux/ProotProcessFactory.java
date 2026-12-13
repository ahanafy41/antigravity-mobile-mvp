package com.ahmed.agyhub.mobile.linux;

import android.content.Context;
import android.os.Environment;
import android.system.ErrnoException;
import android.system.Os;
import com.ahmed.agyhub.mobile.LinuxEnv;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

public final class ProotProcessFactory {
    private ProotProcessFactory() {}

    public static ProcessBuilder buildProotProcess(Context ctx, String cwdInLinux, String... command) {
        String libDir = ctx.getApplicationInfo().nativeLibraryDir;
        File rootfs = LinuxPaths.getRootfsDir(ctx);
        File prootTmp = new File(ctx.getCacheDir(), "proot-tmp");
        File ws = new File(rootfs, "root/workspace");
        prootTmp.mkdirs(); ws.mkdirs(); new File(rootfs, "root/.ssh").mkdirs();

        List<String> args = new ArrayList<>();
        args.add(new File(libDir, "libproot.so").getAbsolutePath()); args.add("--link2symlink"); args.add("-0");
        args.add("-r"); args.add(rootfs.getAbsolutePath());
        for (String b : new String[]{"/dev", "/proc", "/sys", "/system", "/vendor"}) { args.add("-b"); args.add(b); }
        if (new File("/apex").exists()) { args.add("-b"); args.add("/apex"); }
        args.add("-b"); args.add(libDir + ":" + libDir);
        args.add("-b"); args.add(LinuxPaths.getPersistentGeminiDir(ctx).getAbsolutePath() + ":/root/.gemini");
        args.add("-b"); args.add(LinuxPaths.getPersistentSshDir(ctx).getAbsolutePath() + ":/root/.ssh");
        args.add("-b"); args.add(LinuxPaths.getLinuxTmpDir(ctx).getAbsolutePath() + ":/tmp");
        args.add("-b"); args.add(LinuxPaths.getLinuxShmDir(ctx).getAbsolutePath() + ":/dev/shm");
        bindStorage(ctx, rootfs, ws, args);
        args.add("-w"); args.add(cwdInLinux != null ? cwdInLinux : "/root/workspace");
        for (String c : command) args.add(c);

        ProcessBuilder pb = new ProcessBuilder(args);
        pb.directory(ctx.getFilesDir()); pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        env.remove("LD_LIBRARY_PATH"); env.remove("LD_PRELOAD");
        env.put("PROOT_TMP_DIR", prootTmp.getAbsolutePath());
        File l64 = new File(libDir, "libproot_loader.so"), l32 = new File(libDir, "libproot_loader32.so");
        if (l64.exists()) env.put("PROOT_LOADER", l64.getAbsolutePath());
        if (l32.exists()) env.put("PROOT_LOADER_32", l32.getAbsolutePath());
        env.put("HOME", "/root"); env.put("USER", "root"); env.put("TERM", "xterm-256color");
        env.put("LANG", "C.UTF-8"); env.put("TMPDIR", "/tmp"); env.put("TZ", TimeZone.getDefault().getID());
        env.put("DEBIAN_FRONTEND", "noninteractive");
        com.ahmed.agyhub.mobile.core.LinuxEnvConfigDefaults.applyProotEnv(env);
        env.put("PATH", "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
        return pb;
    }

    private static void bindStorage(Context ctx, File rootfs, File ws, List<String> args) {
        File sd = Environment.getExternalStorageDirectory();
        if (sd != null && sd.exists()) {
            new File(rootfs, "sdcard").mkdirs(); new File(rootfs, "storage/emulated/0").mkdirs();
            args.add("-b"); args.add(sd.getAbsolutePath() + ":/sdcard");
            args.add("-b"); args.add(sd.getAbsolutePath() + ":/storage/emulated/0");
            File link = new File(ws, "sdcard");
            if (!link.exists()) try { Os.symlink("/sdcard", link.getAbsolutePath()); } catch (ErrnoException ignored) {}
        }
        List<File> rem = RemovableStorageFinder.getRemovableStorageDirs(ctx);
        for (int i = 0; i < rem.size(); i++) {
            String rp = rem.get(i).getAbsolutePath(), shortM = (i == 0) ? "/ext_sd" : ("/ext_sd" + (i + 1));
            new File(rootfs, rp.startsWith("/") ? rp.substring(1) : rp).mkdirs();
            new File(rootfs, shortM.substring(1)).mkdirs();
            args.add("-b"); args.add(rp + ":" + rp); args.add("-b"); args.add(rp + ":" + shortM);
            if (i == 0) {
                File link = new File(ws, "ext_sd");
                if (!link.exists()) try { Os.symlink("/ext_sd", link.getAbsolutePath()); } catch (ErrnoException ignored) {}
            }
        }
    }

    public static int runCommandBlocking(Context ctx, String cmd, LinuxEnv.OutputListener out) throws IOException {
        Process p = startInteractiveCommand(ctx, cmd);
        try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) if (out != null) out.onLine(line);
            return p.waitFor();
        } catch (InterruptedException e) { p.destroyForcibly(); Thread.currentThread().interrupt(); return -1; }
    }

    public static Process startInteractiveCommand(Context ctx, String cmd) throws IOException {
        ProcessBuilder pb = buildProotProcess(ctx, "/root/workspace", "/bin/bash", "-lc", cmd);
        File devNull = new File("/dev/null");
        if (devNull.exists()) pb.redirectInput(ProcessBuilder.Redirect.from(devNull));
        Process p = pb.start();
        try { p.getOutputStream().close(); } catch (IOException ignored) {}
        return p;
    }
}
