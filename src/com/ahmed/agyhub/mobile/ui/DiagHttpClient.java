package com.ahmed.agyhub.mobile.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class DiagHttpClient {

    public static final class HttpResult {
        public final int code;
        public final String body;

        public HttpResult(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private DiagHttpClient() {
    }

    public static HttpResult request(String method, String urlStr, String authHeader, String body) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod(method);
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(8000);
            if (authHeader != null) conn.setRequestProperty("Authorization", authHeader);
            if (body != null) {
                byte[] data = body.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setFixedLengthStreamingMode(data.length);
                try (OutputStream os = conn.getOutputStream()) { os.write(data); }
            }
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            String respBody = "";
            if (is != null) {
                try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
                    respBody = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return new HttpResult(code, respBody);
        } finally {
            conn.disconnect();
        }
    }
}
