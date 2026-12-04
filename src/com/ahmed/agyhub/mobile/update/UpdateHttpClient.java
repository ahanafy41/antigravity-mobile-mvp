package com.ahmed.agyhub.mobile.update;

import com.ahmed.agyhub.mobile.core.SetupProgressFormatter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class UpdateHttpClient {

    static final class HttpResponse {
        final int code;
        final String body;
        HttpResponse(int code, String body) { this.code = code; this.body = body; }
    }

    private UpdateHttpClient() {}

    static HttpResponse fetchJson(String urlStr, String token) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setConnectTimeout(10000); conn.setReadTimeout(15000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "Antigravity-Updater");
            if (token != null && !token.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + token);
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            String body = "";
            if (is != null) {
                try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
                    body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return new HttpResponse(code, body);
        } finally { conn.disconnect(); }
    }

    static void downloadApk(String urlStr, String token, boolean apiAsset,
                            File dest, AppUpdateManager.StatusCallback cb) throws IOException {
        String current = urlStr;
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000); conn.setReadTimeout(45000); conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "Antigravity-Updater");
            if (apiAsset && token != null && current.contains("api.github.com")) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
                conn.setRequestProperty("Accept", "application/octet-stream");
            }
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location"); conn.disconnect();
                if (loc == null) throw new IOException("Redirect without Location");
                current = loc; continue;
            }
            if (code != 200) { conn.disconnect(); throw new IOException("HTTP " + code); }
            break;
        }
        if (conn == null) throw new IOException("تعذر فتح الاتصال");
        long total = conn.getContentLengthLong();
        try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(dest)) {
            byte[] buf = new byte[32768]; long downloaded = 0L; int lastBucket = 0; int n;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n); downloaded += n;
                if (total > 0 && cb != null) {
                    int bucket = SetupProgressFormatter.downloadBucket((int) ((downloaded * 100) / total));
                    if (bucket > lastBucket) { lastBucket = bucket; cb.onStatus("جاري تحميل التحديث: " + bucket + "%"); }
                }
            }
        } finally { conn.disconnect(); }
    }
}
