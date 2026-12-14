package com.ahmed.agyhub.mobile.desktop;

import android.content.Context;
import com.ahmed.agyhub.mobile.LinuxEnv;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** HTTP and Debian PRoot shell helpers for DesktopInstaller. */
final class DesktopShellUtil {

    private DesktopShellUtil() {}

    static String fetchText(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "Antigravity-Android/0.7.17");
        try (InputStream is = conn.getInputStream()) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int r;
            while ((r = is.read(buf)) != -1) bos.write(buf, 0, r);
            return bos.toString("UTF-8");
        } finally {
            conn.disconnect();
        }
    }

    static int runDebianCmd(Context ctx, String bashCmd) throws Exception {
        Process p = LinuxEnv.buildProotProcess(ctx, "/root", "/bin/bash", "-lc", bashCmd).start();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            while (br.readLine() != null) { /* drain stdout/stderr */ }
        }
        return p.waitFor();
    }
}
