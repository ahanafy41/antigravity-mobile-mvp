package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.webkit.WebView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Captures a PNG screenshot of the in-app WebView on the UI thread.
 */
public final class BrowserScreenshotHelper {

    private BrowserScreenshotHelper() {}

    public static String capturePng(Activity activity, WebView webView, File outFile) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Bitmap> bmpRef = new AtomicReference<>(null);
        AtomicReference<String> errRef = new AtomicReference<>(null);
        activity.runOnUiThread(() -> {
            try {
                int w = webView.getWidth() > 0 ? webView.getWidth() : 1080;
                int h = webView.getHeight() > 0 ? webView.getHeight() : 1920;
                if (webView.getWidth() <= 0 || webView.getHeight() <= 0) {
                    webView.measure(
                            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
                    webView.layout(0, 0, w, h);
                }
                Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                webView.draw(canvas);
                bmpRef.set(bmp);
            } catch (Throwable t) {
                errRef.set("Screenshot failed: " + t.getMessage());
            } finally {
                latch.countDown();
            }
        });
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) return "Screenshot timed out";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Screenshot interrupted";
        }
        if (errRef.get() != null) return errRef.get();
        Bitmap bmp = bmpRef.get();
        if (bmp == null) return "Empty screenshot bitmap";
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 92, fos);
            return null;
        } catch (Exception e) {
            return "Failed to save PNG: " + e.getMessage();
        } finally {
            bmp.recycle();
        }
    }
}
