package com.ahmed.agyhub.mobile.ui;

import android.content.Context;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Asset script loader (legacy main.js byte-patching retired; streaming settles natively). */
public final class MainJsPatcher {

    public WebResourceResponse maybeIntercept(WebResourceRequest request) {
        return null;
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
