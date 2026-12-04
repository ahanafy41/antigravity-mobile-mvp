package com.ahmed.agyhub.mobile.bridge;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class ClipboardTools {

    private final Context ctx;

    public ClipboardTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject readClipboard() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_CLIPBOARD)) {
            return BridgeJson.err("قراءة/كتابة الحافظة معطّلة من إعدادات جسر أندرويد.");
        }
        AtomicReference<String> clipText = new AtomicReference<>(null);
        AtomicReference<String> errRef = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                        && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(ctx);
                    clipText.set(cs != null ? cs.toString() : "");
                }
            } catch (Exception e) {
                errRef.set(e.getMessage());
            } finally {
                latch.countDown();
            }
        });
        awaitLatch(latch);
        if (errRef.get() != null) return BridgeJson.err("تعذر قراءة الحافظة: " + errRef.get());
        JSONObject out = BridgeJson.ok();
        if (clipText.get() == null) {
            out.put("text", "");
            out.put("note", "الحافظة فارغة أو محجوبة لأن التطبيق في الخلفية (قيد أندرويد 10+). افتح التطبيق في الواجهة لقراءتها.");
        } else {
            out.put("text", clipText.get());
        }
        return out;
    }

    public JSONObject writeClipboard(String text) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_CLIPBOARD)) {
            return BridgeJson.err("قراءة/كتابة الحافظة معطّلة من إعدادات جسر أندرويد.");
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> errRef = new AtomicReference<>(null);
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Antigravity", text));
            } catch (Exception e) {
                errRef.set(e.getMessage());
            } finally {
                latch.countDown();
            }
        });
        awaitLatch(latch);
        if (errRef.get() != null) return BridgeJson.err("تعذر الكتابة في الحافظة: " + errRef.get());
        return BridgeJson.ok().put("length", text.length());
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
