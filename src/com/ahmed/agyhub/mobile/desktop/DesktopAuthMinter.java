package com.ahmed.agyhub.mobile.desktop;

import com.ahmed.agyhub.mobile.core.BridgePolicy;
import com.ahmed.agyhub.mobile.core.DesktopReleaseParser;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Mints a single-use UI bootstrap token from local language_server POST /auth/mint.
 * Self-signed TLS trust is strictly scoped to loopback (127.0.0.1 / localhost).
 */
public final class DesktopAuthMinter {

    private DesktopAuthMinter() {}

    public static String mintBootstrapTokenOnce(int port, boolean https, String csrfToken) {
        HttpURLConnection conn = null;
        try {
            String scheme = https ? "https" : "http";
            URL url = new URL(scheme + "://127.0.0.1:" + port + "/auth/mint");
            if (!BridgePolicy.isLocalHost(url.getHost())) return null;
            conn = (HttpURLConnection) url.openConnection();
            if (conn instanceof HttpsURLConnection) {
                HttpsURLConnection h = (HttpsURLConnection) conn;
                h.setSSLSocketFactory(createLoopbackSocketFactory());
                h.setHostnameVerifier((host, session) -> BridgePolicy.isLocalHost(host));
            }
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(4000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("X-Codeium-Csrf-Token", csrfToken);
            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) { os.write(body); }
            int code = conn.getResponseCode();
            if (code != 200) return null;
            try (InputStream is = conn.getInputStream()) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[1024];
                int r;
                while ((r = is.read(buf)) != -1 && bos.size() < 4096) bos.write(buf, 0, r);
                return DesktopReleaseParser.parseBootstrapToken(bos.toString("UTF-8"));
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static SSLSocketFactory createLoopbackSocketFactory() throws Exception {
        TrustManager[] tm = new TrustManager[]{ new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String a) {}
            @Override public void checkServerTrusted(X509Certificate[] c, String a) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }};
        SSLContext sc = SSLContext.getInstance("TLS");
        sc.init(null, tm, new SecureRandom());
        return sc.getSocketFactory();
    }
}
