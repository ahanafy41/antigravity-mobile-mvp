package com.ahmed.agyhub.mobile.linux;

import android.content.Context;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Configures Debian rootfs base files (/etc/resolv.conf, hosts, .bashrc, .tmux.conf).
 */
public final class RootfsConfigWriter {

    private RootfsConfigWriter() {}

    public static void configureBase(Context ctx, File rootfs) throws IOException {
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
        //noinspection ResultOfMethodCallIgnored
        new File(rootDir, "workspace").mkdirs();
        //noinspection ResultOfMethodCallIgnored
        new File(rootDir, ".gemini").mkdirs();
        //noinspection ResultOfMethodCallIgnored
        new File(rootDir, ".ssh").mkdirs();
        LinuxPaths.getPersistentGeminiDir(ctx);
        LinuxPaths.getPersistentSshDir(ctx);

        try (FileWriter fw = new FileWriter(new File(rootDir, ".bashrc"))) {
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

        AgyAndroidCliWriter.writeCliScript(rootfs);
        GeminiEnvGuideWriter.writeIfMissing(ctx);
    }
}
