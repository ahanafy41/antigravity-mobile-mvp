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

    private static final String[] A11Y_ASSETS = {
            "a11y_fix.js",
            "a11y_typeahead_core.js",
            "a11y_typeahead_bridge.js",
            "a11y_typeahead_ui.js",
            "a11y_typeahead.js",
            "a11y_submenu_core.js",
            "a11y_submenu.js"
    };

    public static String readA11yBundle(Context ctx) {
        StringBuilder sb = new StringBuilder();
        for (String asset : A11Y_ASSETS) {
            String part = readAssetText(ctx, asset);
            if (!part.isEmpty()) sb.append(part).append(";\n");
        }
        return sb.toString();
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
