package com.ahmed.agyhub.mobile;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Phase 1 hardware, audio, location, TTS, WakeLock, and Toast tools for AndroidBridgeServer.
 * Always returns unified JSON: {"ok": true, ...} or {"ok": false, "error": "..."}.
 */
public final class AndroidHardwareTools {

    private final Context ctx;
    private volatile TextToSpeech ttsEngine;
    private volatile boolean ttsReady = false;
    private final Object ttsLock = new Object();

    public AndroidHardwareTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public void shutdown() {
        synchronized (ttsLock) {
            if (ttsEngine != null) {
                try {
                    ttsEngine.stop();
                    ttsEngine.shutdown();
                } catch (Exception ignored) {
                }
                ttsEngine = null;
                ttsReady = false;
            }
        }
    }

    public JSONObject setTorch(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        boolean enabled = args.optBoolean("enabled", true);
        CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) {
            return err("CameraManager غير متاح على هذا الجهاز.");
        }
        try {
            String targetId = null;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics chars = cm.getCameraCharacteristics(id);
                Boolean hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(hasFlash)) {
                    Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
                    targetId = id;
                    if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                        break;
                    }
                }
            }
            if (targetId == null) {
                return err("لا يوجد فلاش متاح على هذا الجهاز.");
            }
            cm.setTorchMode(targetId, enabled);
            return ok()
                    .put("enabled", enabled)
                    .put("camera_id", targetId);
        } catch (Exception e) {
            return err("تعذر التحكم في الفلاش: " + e.getMessage());
        }
    }

    public JSONObject vibrate(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        Vibrator vibrator = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return err("محرك الاهتزاز غير متاح على هذا الجهاز.");
        }
        try {
            JSONArray patternArr = args.optJSONArray("pattern");
            if (patternArr != null && patternArr.length() > 0) {
                int len = Math.min(patternArr.length(), 32);
                long[] timings = new long[len];
                for (int i = 0; i < len; i++) {
                    timings[i] = Math.max(0L, Math.min(10000L, patternArr.optLong(i, 100L)));
                }
                vibrator.vibrate(VibrationEffect.createWaveform(timings, -1));
                return ok().put("pattern_length", len);
            }
            long duration = Math.max(10L, Math.min(10000L, args.optLong("duration_ms", 300L)));
            vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE));
            return ok().put("duration_ms", duration);
        } catch (Exception e) {
            return err("تعذر تشغيل الاهتزاز: " + e.getMessage());
        }
    }

    public JSONObject getLocation(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        boolean fineOk = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarseOk = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (!fineOk && !coarseOk) {
            return permissionRequired(Manifest.permission.ACCESS_FINE_LOCATION);
        }

        LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return err("LocationManager غير متاح.");
        }

        String requested = args.optString("provider", "auto").trim().toLowerCase(Locale.US);
        long timeoutMs = Math.max(2000L, Math.min(30000L, args.optLong("timeout_ms", 10000L)));
        boolean allowCached = args.optBoolean("allow_cached", true);

        String provider = resolveProvider(lm, requested, fineOk);
        if (provider == null) {
            return err("خدمات الموقع (GPS أو الشبكة) غير مفعّلة على الموبايل.");
        }

        AtomicReference<Location> freshLoc = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);
        Handler mainHandler = new Handler(Looper.getMainLooper());
        LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                freshLoc.set(location);
                latch.countDown();
            }

            @Override
            public void onStatusChanged(String p, int status, Bundle extras) {}

            @Override
            public void onProviderEnabled(String p) {}

            @Override
            public void onProviderDisabled(String p) {}
        };

        try {
            mainHandler.post(() -> {
                try {
                    lm.requestSingleUpdate(provider, listener, Looper.getMainLooper());
                } catch (SecurityException | IllegalArgumentException e) {
                    latch.countDown();
                }
            });
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            mainHandler.post(() -> {
                try {
                    lm.removeUpdates(listener);
                } catch (Exception ignored) {
                }
            });
        }

        Location loc = freshLoc.get();
        boolean cached = false;
        if (loc == null && allowCached) {
            loc = findBestLastKnown(lm, fineOk);
            cached = (loc != null);
        }
        if (loc == null) {
            return err("تعذر الحصول على الموقع خلال المهلة (" + timeoutMs + "ms). تأكد من تفعيل GPS.");
        }

        return ok()
                .put("latitude", loc.getLatitude())
                .put("longitude", loc.getLongitude())
                .put("accuracy_m", loc.getAccuracy())
                .put("altitude_m", loc.getAltitude())
                .put("provider", loc.getProvider())
                .put("timestamp_ms", loc.getTime())
                .put("cached", cached);
    }

    private String resolveProvider(LocationManager lm, String requested, boolean fineOk) {
        if ("gps".equals(requested) && fineOk && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            return LocationManager.GPS_PROVIDER;
        }
        if ("network".equals(requested) && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            return LocationManager.NETWORK_PROVIDER;
        }
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            return LocationManager.NETWORK_PROVIDER;
        }
        if (fineOk && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            return LocationManager.GPS_PROVIDER;
        }
        return null;
    }

    private Location findBestLastKnown(LocationManager lm, boolean fineOk) {
        Location best = null;
        String[] providers = fineOk
                ? new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}
                : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER};
        for (String p : providers) {
            try {
                Location cand = lm.getLastKnownLocation(p);
                if (cand != null && (best == null || cand.getTime() > best.getTime())) {
                    best = cand;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        return best;
    }

    public JSONObject handleVolume(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) {
            return err("AudioManager غير متاح.");
        }
        String streamName = args.optString("stream", "all").trim().toLowerCase(Locale.US);
        boolean hasSet = args.has("level") || args.has("percent");

        if (!hasSet && "all".equals(streamName)) {
            JSONObject streams = new JSONObject();
            streams.put("media", readStreamInfo(am, AudioManager.STREAM_MUSIC));
            streams.put("ring", readStreamInfo(am, AudioManager.STREAM_RING));
            streams.put("alarm", readStreamInfo(am, AudioManager.STREAM_ALARM));
            streams.put("notification", readStreamInfo(am, AudioManager.STREAM_NOTIFICATION));
            return ok().put("streams", streams);
        }

        if ("all".equals(streamName)) {
            streamName = "media";
        }
        int streamType = mapStream(streamName);
        if (streamType < 0) {
            return err("نوع الصوت غير معروف. القيم المدعومة: media, ring, alarm, notification, all");
        }

        if (hasSet) {
            int max = am.getStreamMaxVolume(streamType);
            int target;
            if (args.has("percent")) {
                int pct = Math.max(0, Math.min(100, args.optInt("percent", 50)));
                target = Math.round((pct / 100f) * max);
            } else {
                target = Math.max(0, Math.min(max, args.optInt("level", max / 2)));
            }
            try {
                am.setStreamVolume(streamType, target, 0);
            } catch (SecurityException e) {
                return err("تعذر تغيير مستوى الصوت بسبب وضع عدم الإزعاج (Do Not Disturb): " + e.getMessage());
            }
        }

        return ok()
                .put("stream", streamName)
                .put("volume", readStreamInfo(am, streamType));
    }

    private JSONObject readStreamInfo(AudioManager am, int streamType) throws JSONException {
        int cur = am.getStreamVolume(streamType);
        int max = am.getStreamMaxVolume(streamType);
        int pct = max > 0 ? Math.round((cur * 100f) / max) : 0;
        return new JSONObject()
                .put("level", cur)
                .put("max", max)
                .put("percent", pct);
    }

    private int mapStream(String name) {
        switch (name) {
            case "media":
            case "music":
                return AudioManager.STREAM_MUSIC;
            case "ring":
                return AudioManager.STREAM_RING;
            case "alarm":
                return AudioManager.STREAM_ALARM;
            case "notification":
                return AudioManager.STREAM_NOTIFICATION;
            default:
                return -1;
        }
    }

    public JSONObject speakTts(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        String text = args.optString("text", "").trim();
        if (text.isEmpty()) {
            return err("يجب تمرير النص المطلوب نطقه في الحقل text.");
        }
        if (!ensureTtsInitialized()) {
            return err("تعذر تهيئة محرك النطق الصوتي TextToSpeech على هذا الجهاز.");
        }

        String lang = args.optString("lang", "auto").trim();
        if (lang.isEmpty() || "auto".equalsIgnoreCase(lang)) {
            lang = containsArabic(text) ? "ar" : "en";
        }
        Locale locale = Locale.forLanguageTag(lang.replace('_', '-'));
        float rate = (float) Math.max(0.5, Math.min(2.0, args.optDouble("rate", 1.0)));
        float pitch = (float) Math.max(0.5, Math.min(2.0, args.optDouble("pitch", 1.0)));
        int queueMode = "add".equalsIgnoreCase(args.optString("queue", "flush"))
                ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH;

        synchronized (ttsLock) {
            if (ttsEngine == null || !ttsReady) {
                return err("محرك النطق الصوتي غير جاهز.");
            }
            ttsEngine.setLanguage(locale);
            ttsEngine.setSpeechRate(rate);
            ttsEngine.setPitch(pitch);
            int res = ttsEngine.speak(text, queueMode, null, UUID.randomUUID().toString());
            if (res != TextToSpeech.SUCCESS) {
                return err("فشل بدء النطق الصوتي (كود: " + res + ").");
            }
        }
        return ok()
                .put("spoken", true)
                .put("lang", lang)
                .put("length", text.length());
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
            try {
                latch.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return initOk.get();
        }
    }

    private static boolean containsArabic(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) return true;
        }
        return false;
    }

    public JSONObject handleWakeLock(JSONObject args) throws JSONException {
        if (args.has("enabled")) {
            boolean enabled = args.optBoolean("enabled", true);
            HubService.setWakeLockPreferred(ctx, enabled);
            Intent i = new Intent(ctx, HubService.class);
            i.setAction(HubService.ACTION_SET_WAKELOCK);
            i.putExtra(HubService.EXTRA_ENABLED, enabled);
            if (Build.VERSION.SDK_INT >= 26) {
                ctx.startForegroundService(i);
            } else {
                ctx.startService(i);
            }
            return ok()
                    .put("requested", enabled)
                    .put("wakelock_preferred", enabled);
        }
        return ok()
                .put("wakelock_active", HubService.wakeLockActive)
                .put("wakelock_preferred", HubService.isWakeLockPreferred(ctx));
    }

    public JSONObject showToast(JSONObject args) throws JSONException {
        String message = args.optString("message", "").trim();
        if (message.isEmpty()) {
            return err("يجب تمرير نص الرسالة في الحقل message.");
        }
        int dur = args.optBoolean("long_duration", false) ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT;
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(ctx, message, dur).show());
        return ok().put("shown", true).put("message", message);
    }

    private static JSONObject ok() throws JSONException {
        return new JSONObject().put("ok", true);
    }

    private static JSONObject err(String message) throws JSONException {
        return new JSONObject()
                .put("_isError", true)
                .put("ok", false)
                .put("error", message);
    }

    private static JSONObject permissionRequired(String permission) throws JSONException {
        return new JSONObject()
                .put("_isError", true)
                .put("ok", false)
                .put("error", "permission_required")
                .put("permission", permission);
    }
}
