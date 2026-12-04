package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TtsTool {

    private final Context ctx;
    private volatile TextToSpeech ttsEngine;
    private volatile boolean ttsReady = false;
    private final Object ttsLock = new Object();

    public TtsTool(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public void shutdown() {
        synchronized (ttsLock) {
            if (ttsEngine != null) {
                try { ttsEngine.stop(); ttsEngine.shutdown(); } catch (Exception ignored) {}
                ttsEngine = null;
                ttsReady = false;
            }
        }
    }

    public JSONObject speakTts(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        String text = args.optString("text", "").trim();
        if (text.isEmpty()) return BridgeJson.err("يجب تمرير النص المطلوب نطقه في الحقل text.");
        if (!ensureTtsInitialized()) return BridgeJson.err("تعذر تهيئة محرك النطق الصوتي TextToSpeech على هذا الجهاز.");

        String lang = args.optString("lang", "auto").trim();
        if (lang.isEmpty() || "auto".equalsIgnoreCase(lang)) lang = BridgePolicy.containsArabic(text) ? "ar" : "en";
        Locale locale = Locale.forLanguageTag(lang.replace('_', '-'));
        float rate = (float) Math.max(0.5, Math.min(2.0, args.optDouble("rate", 1.0)));
        float pitch = (float) Math.max(0.5, Math.min(2.0, args.optDouble("pitch", 1.0)));
        int queueMode = "add".equalsIgnoreCase(args.optString("queue", "flush"))
                ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH;

        synchronized (ttsLock) {
            if (ttsEngine == null || !ttsReady) return BridgeJson.err("محرك النطق الصوتي غير جاهز.");
            ttsEngine.setLanguage(locale);
            ttsEngine.setSpeechRate(rate);
            ttsEngine.setPitch(pitch);
            int res = ttsEngine.speak(text, queueMode, null, UUID.randomUUID().toString());
            if (res != TextToSpeech.SUCCESS) return BridgeJson.err("فشل بدء النطق الصوتي (كود: " + res + ").");
        }
        return BridgeJson.ok().put("spoken", true).put("lang", lang).put("length", text.length());
    }

    private boolean ensureTtsInitialized() {
        if (ttsReady && ttsEngine != null) return true;
        synchronized (ttsLock) {
            if (ttsReady && ttsEngine != null) return true;
            CountDownLatch latch = new CountDownLatch(1);
            AtomicBoolean initOk = new AtomicBoolean(false);
            new Handler(Looper.getMainLooper()).post(() -> {
                ttsEngine = new TextToSpeech(ctx, status -> {
                    initOk.set(status == TextToSpeech.SUCCESS);
                    ttsReady = (status == TextToSpeech.SUCCESS);
                    latch.countDown();
                });
            });
            try { latch.await(5, TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return initOk.get();
        }
    }
}
