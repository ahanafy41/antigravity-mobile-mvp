package com.ahmed.agyhub.mobile.ui;

import android.content.Context;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class MainJsPatcher {

    private static final String MAIN_JS_OLD = "if(!c&&d.current.size===0)return f.current=a;";
    private static final String MAIN_JS_NEW = "return a;";

    private volatile String cachedUrl = null;
    private volatile byte[] cachedBytes = null;

    public WebResourceResponse maybeIntercept(WebResourceRequest request) {
        if (request == null || !"GET".equalsIgnoreCase(request.getMethod())) return null;
        Uri uri = request.getUrl();
        if (uri == null || !BridgePolicy.isLocalHost(uri.getHost()) || !"/main.js".equals(uri.getPath())) return null;
        String urlStr = uri.toString();
        byte[] patched = cachedBytes;
        if (patched == null || !urlStr.equals(cachedUrl)) {
            patched = fetchAndPatch(urlStr);
            if (patched == null) return null;
            cachedUrl = urlStr;
            cachedBytes = patched;
        }
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-cache");
        return new WebResourceResponse("text/javascript", "utf-8", 200, "OK", headers, new ByteArrayInputStream(patched));
    }

    private static byte[] fetchAndPatch(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("Accept-Encoding", "identity");
            if (conn.getResponseCode() != 200) return null;
            try (InputStream is = conn.getInputStream(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                String body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                return body.replace(MAIN_JS_OLD, MAIN_JS_NEW).getBytes(StandardCharsets.UTF_8);
            }
        } catch (IOException e) { return null; }
        finally { if (conn != null) conn.disconnect(); }
    }

    public static String readAssetText(Context ctx, String name) {
        try (InputStream is = ctx.getAssets().open(name); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) { return ""; }
    }
}
