package com.ahmed.agyhub.mobile.plugins;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Streaming HTTPS downloader with redirect handling for plugin ZIP archives.
 */
final class PluginHttpDownloader {

    private PluginHttpDownloader() {}

    static void downloadFile(String urlStr, File dest) throws IOException {
        String current = urlStr;
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(45000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "Antigravity-PluginStore");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new IOException("Redirect without Location");
                current = loc;
                continue;
            }
            if (code != 200) {
                conn.disconnect();
                throw new IOException("HTTP " + code);
            }
            break;
        }
        if (conn == null) throw new IOException("تعذر فتح الاتصال");
        try (InputStream is = conn.getInputStream();
             FileOutputStream fos = new FileOutputStream(dest)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
        } finally {
            conn.disconnect();
        }
    }
}
