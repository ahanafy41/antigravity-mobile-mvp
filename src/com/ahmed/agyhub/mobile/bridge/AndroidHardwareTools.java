package com.ahmed.agyhub.mobile.bridge;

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
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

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
 * Phase 1 hardware, audio, location, TTS, WakeLock, and Toast tools.
 * Uses API 30+ LocationManager.getCurrentLocation and shares CAMERA_LOCK with Camera2 capture.
 */
public final class AndroidHardwareTools {

    public static final Object CAMERA_LOCK = new Object();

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
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        boolean enabled = args.optBoolean("enabled", true);
        CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) {
            return BridgeJson.err("CameraManager غير متاح على هذا الجهاز.");
        }
        synchronized (CAMERA_LOCK) {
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
                    return BridgeJson.err("لا يوجد فلاش متاح على هذا الجهاز.");
                }
                cm.setTorchMode(targetId, enabled);
                return BridgeJson.ok()
                        .put("enabled", enabled)
                        .put("camera_id", targetId);
            } catch (Exception e) {
                return BridgeJson.err("تعذر التحكم في الفلاش: " + e.getMessage());
            }
        }
    }

    public JSONObject vibrate(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        Vibrator vibrator = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return BridgeJson.err("محرك الاهتزاز غير متاح على هذا الجهاز.");
        }
        try {
            JSONArray patternArr = args.optJSONArray("pattern");
            if (patternArr != null && patternArr.length() > 0) {
                int len = Math.min(patternArr.length(), 32);
                long[] timings = new long[len];
                for (int i = 0; i < len; i++) {
                    timings[i] = BridgePolicy.clampLong(patternArr.optLong(i, 100L), 0L, 10000L);
                }
                vibrator.vibrate(VibrationEffect.createWaveform(timings, -1));
                return BridgeJson.ok().put("pattern_length", len);
            }
            long duration = BridgePolicy.clampLong(args.optLong("duration_ms", 300L), 10L, 10000L);
            vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE));
            return BridgeJson.ok().put("duration_ms", duration);
        } catch (Exception e) {
            return BridgeJson.err("تعذر تشغيل الاهتزاز: " + e.getMessage());
        }
    }

    public JSONObject getLocation(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        boolean fineOk = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarseOk = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (!fineOk && !coarseOk) {
            return BridgeJson.permissionRequired(Manifest.permission.ACCESS_FINE_LOCATION);
        }

        LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return BridgeJson.err("LocationManager غير متاح.");
        }

        String requested = args.optString("provider", "auto").trim().toLowerCase(Locale.US);
        long timeoutMs = BridgePolicy.clampLong(args.optLong("timeout_ms", 10000L), 2000L, 30000L);
        boolean allowCached = args.optBoolean("allow_cached", true);

        String provider = resolveProvider(lm, requested, fineOk);
        if (provider == null) {
            return BridgeJson.err("خدمات الموقع (GPS أو الشبكة) غير مفعّلة على الموبايل.");
        }

        Location loc = requestFreshLocation(lm, provider, timeoutMs);
        boolean cached = false;
        if (loc == null && allowCached) {
            loc = findBestLastKnown(lm, fineOk);
            cached = (loc != null);
        }
        if (loc == null) {
            return BridgeJson.err("تعذر الحصول على الموقع خلال المهلة (" + timeoutMs + "ms). تأكد من تفعيل GPS.");
        }

        return BridgeJson.ok()
                .put("latitude", loc.getLatitude())
                .put("longitude", loc.getLongitude())
                .put("accuracy_m", loc.getAccuracy())
                .put("altitude_m", loc.getAltitude())
                .put("provider", loc.getProvider())
                .put("timestamp_ms", loc.getTime())
                .put("cached", cached);
    }

    private Location requestFreshLocation(LocationManager lm, String provider, long timeoutMs) {
        AtomicReference<Location> freshLoc = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);

        if (Build.VERSION.SDK_INT >= 30) {
            CancellationSignal cancel = new CancellationSignal();
            try {
                lm.getCurrentLocation(provider, cancel, ctx.getMainExecutor(), location -> {
                    freshLoc.set(location);
                    latch.countDown();
                });
                if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                    cancel.cancel();
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            } catch (InterruptedException e) {
                cancel.cancel();
                Thread.currentThread().interrupt();
            }
            return freshLoc.get();
        }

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
                    //noinspection deprecation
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
        return freshLoc.get();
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
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) {
            return BridgeJson.err("AudioManager غير متاح.");
        }
        String streamName = args.optString("stream", "all").trim().toLowerCase(Locale.US);
        boolean hasSet = args.has("level") || args.has("percent");

        if (!hasSet && "all".equals(streamName)) {
            JSONObject streams = new JSONObject();
            streams.put("media", readStreamInfo(am, AudioManager.STREAM_MUSIC));
            streams.put("ring", readStreamInfo(am, AudioManager.STREAM_RING));
            streams.put("alarm", readStreamInfo(am, AudioManager.STREAM_ALARM));
            streams.put("notification", readStreamInfo(am, AudioManager.STREAM_NOTIFICATION));
            return BridgeJson.ok().put("streams", streams);
        }

        if ("all".equals(streamName)) streamName = "media";
        int streamType = mapStream(streamName);
        if (streamType < 0) {
            return BridgeJson.err("نوع الصوت غير معروف. القيم المدعومة: media, ring, alarm, notification, all");
        }

        if (hasSet) {
            int max = am.getStreamMaxVolume(streamType);
            int target;
            if (args.has("percent")) {
                int pct = BridgePolicy.clampInt(args.optInt("percent", 50), 0, 100);
                target = Math.round((pct / 100f) * max);
            } else {
                target = BridgePolicy.clampInt(args.optInt("level", max / 2), 0, max);
            }
            try {
                am.setStreamVolume(streamType, target, 0);
            } catch (SecurityException e) {
                return BridgeJson.err("تعذر تغيير مستوى الصوت بسبب وضع عدم الإزعاج (Do Not Disturb): " + e.getMessage());
            }
        }

        return BridgeJson.ok()
                .put("stream", streamName)
                .put("volume", readStreamInfo(am, streamType));
    }

    private JSONObject readStreamInfo(AudioManager am, int streamType) throws JSONException {
        int cur = am.getStreamVolume(streamType);
        int max = am.getStreamMaxVolume(streamType);
        int pct = max > 0 ? Math.round((cur * 100f) / max) : 0;
        return new JSONObject().put("level", cur).put("max", max).put("percent", pct);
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
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        String text = args.optString("text", "").trim();
        if (text.isEmpty()) {
            return BridgeJson.err("يجب تمرير النص المطلوب نطقه في الحقل text.");
        }
        if (!ensureTtsInitialized()) {
            return BridgeJson.err("تعذر تهيئة محرك النطق الصوتي TextToSpeech على هذا الجهاز.");
        }

        String lang = args.optString("lang", "auto").trim();
        if (lang.isEmpty() || "auto".equalsIgnoreCase(lang)) {
            lang = BridgePolicy.containsArabic(text) ? "ar" : "en";
        }
        Locale locale = Locale.forLanguageTag(lang.replace('_', '-'));
        float rate = (float) Math.max(0.5, Math.min(2.0, args.optDouble("rate", 1.0)));
        float pitch = (float) Math.max(0.5, Math.min(2.0, args.optDouble("pitch", 1.0)));
        int queueMode = "add".equalsIgnoreCase(args.optString("queue", "flush"))
                ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH;

        synchronized (ttsLock) {
            if (ttsEngine == null || !ttsReady) {
                return BridgeJson.err("محرك النطق الصوتي غير جاهز.");
            }
            ttsEngine.setLanguage(locale);
            ttsEngine.setSpeechRate(rate);
            ttsEngine.setPitch(pitch);
            int res = ttsEngine.speak(text, queueMode, null, UUID.randomUUID().toString());
            if (res != TextToSpeech.SUCCESS) {
                return BridgeJson.err("فشل بدء النطق الصوتي (كود: " + res + ").");
            }
        }
        return BridgeJson.ok()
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
            return BridgeJson.ok()
                    .put("requested", enabled)
                    .put("wakelock_preferred", enabled);
        }
        return BridgeJson.ok()
                .put("wakelock_active", HubService.wakeLockActive)
                .put("wakelock_preferred", HubService.isWakeLockPreferred(ctx));
    }

    public JSONObject showToast(JSONObject args) throws JSONException {
        String message = args.optString("message", "").trim();
        if (message.isEmpty()) {
            return BridgeJson.err("يجب تمرير نص الرسالة في الحقل message.");
        }
        int dur = args.optBoolean("long_duration", false) ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT;
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(ctx, message, dur).show());
        return BridgeJson.ok().put("shown", true).put("message", message);
    }

    public void appendSchemas(JSONArray tools) throws JSONException {
        JSONObject torchProps = new JSONObject();
        torchProps.put("enabled", new JSONObject().put("type", "boolean").put("description", "true to turn flashlight ON, false to turn OFF"));
        tools.put(BridgeJson.makeToolSchema("android_torch",
                "Turn the Android camera flashlight (torch) on or off.",
                torchProps, new JSONArray().put("enabled")));

        JSONObject vibProps = new JSONObject();
        vibProps.put("duration_ms", new JSONObject().put("type", "integer").put("description", "Vibration duration in ms (10..10000, default 300)"));
        vibProps.put("pattern", new JSONObject().put("type", "array")
                .put("items", new JSONObject().put("type", "integer"))
                .put("description", "Optional vibration timing pattern in ms"));
        tools.put(BridgeJson.makeToolSchema("android_vibrate",
                "Vibrate the Android device for a duration or custom timing pattern.",
                vibProps, new JSONArray()));

        JSONObject locProps = new JSONObject();
        locProps.put("provider", new JSONObject().put("type", "string").put("description", "auto (default), gps, or network"));
        locProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (2000..30000, default 10000)"));
        locProps.put("allow_cached", new JSONObject().put("type", "boolean").put("description", "Fall back to last known location (default true)"));
        tools.put(BridgeJson.makeToolSchema("android_location",
                "Get current GPS/network location (latitude, longitude, accuracy, altitude).",
                locProps, new JSONArray()));

        JSONObject volProps = new JSONObject();
        volProps.put("stream", new JSONObject().put("type", "string").put("description", "all, media, ring, alarm, or notification"));
        volProps.put("level", new JSONObject().put("type", "integer").put("description", "Optional raw volume level (0..max)"));
        volProps.put("percent", new JSONObject().put("type", "integer").put("description", "Optional volume percentage (0..100)"));
        tools.put(BridgeJson.makeToolSchema("android_volume",
                "Read or set Android audio stream volume (media, ring, alarm, notification).",
                volProps, new JSONArray()));

        JSONObject ttsProps = new JSONObject();
        ttsProps.put("text", new JSONObject().put("type", "string").put("description", "Text to speak aloud via Android TextToSpeech"));
        ttsProps.put("lang", new JSONObject().put("type", "string").put("description", "auto (default), ar, en, ar-EG, en-US"));
        ttsProps.put("rate", new JSONObject().put("type", "number").put("description", "Speech rate 0.5..2.0 (default 1.0)"));
        ttsProps.put("pitch", new JSONObject().put("type", "number").put("description", "Speech pitch 0.5..2.0 (default 1.0)"));
        ttsProps.put("queue", new JSONObject().put("type", "string").put("description", "flush (default) or add"));
        tools.put(BridgeJson.makeToolSchema("android_tts_speak",
                "Speak Arabic or English text aloud using Android TextToSpeech.",
                ttsProps, new JSONArray().put("text")));

        JSONObject wlProps = new JSONObject();
        wlProps.put("enabled", new JSONObject().put("type", "boolean").put("description", "Optional true/false; omit to read current state"));
        tools.put(BridgeJson.makeToolSchema("android_wakelock",
                "Enable, disable, or inspect the Android PARTIAL_WAKE_LOCK state.",
                wlProps, new JSONArray()));

        JSONObject toastProps = new JSONObject();
        toastProps.put("message", new JSONObject().put("type", "string").put("description", "Short Toast message"));
        toastProps.put("long_duration", new JSONObject().put("type", "boolean").put("description", "Use LENGTH_LONG (default false)"));
        tools.put(BridgeJson.makeToolSchema("android_toast",
                "Display a quick Android Toast popup message on screen.",
                toastProps, new JSONArray().put("message")));
    }
}
