package com.ahmed.agyhub.mobile.bridge;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class LocationTool {

    private final Context ctx;

    public LocationTool(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject getLocation(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        boolean fineOk = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarseOk = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!fineOk && !coarseOk) return BridgeJson.permissionRequired(Manifest.permission.ACCESS_FINE_LOCATION);

        LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return BridgeJson.err("LocationManager غير متاح.");
        String requested = args.optString("provider", "auto").trim().toLowerCase(Locale.US);
        long timeoutMs = BridgePolicy.clampLong(args.optLong("timeout_ms", 10000L), 2000L, 30000L);
        String provider = LocationProviderHelper.resolveProvider(lm, requested, fineOk);
        if (provider == null) return BridgeJson.err("خدمات الموقع (GPS أو الشبكة) غير مفعّلة على الموبايل.");

        Location loc = requestFreshLocation(lm, provider, timeoutMs);
        boolean cached = false;
        if (loc == null && args.optBoolean("allow_cached", true)) {
            loc = LocationProviderHelper.findBestLastKnown(lm, fineOk);
            cached = (loc != null);
        }
        if (loc == null) return BridgeJson.err("تعذر الحصول على الموقع خلال المهلة (" + timeoutMs + "ms). تأكد من تفعيل GPS.");
        return BridgeJson.ok().put("latitude", loc.getLatitude()).put("longitude", loc.getLongitude())
                .put("accuracy_m", loc.getAccuracy()).put("altitude_m", loc.getAltitude())
                .put("provider", loc.getProvider()).put("timestamp_ms", loc.getTime()).put("cached", cached);
    }

    private Location requestFreshLocation(LocationManager lm, String provider, long timeoutMs) {
        AtomicReference<Location> freshLoc = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);
        if (Build.VERSION.SDK_INT >= 30) {
            CancellationSignal cancel = new CancellationSignal();
            try {
                lm.getCurrentLocation(provider, cancel, ctx.getMainExecutor(), l -> { freshLoc.set(l); latch.countDown(); });
                if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) cancel.cancel();
            } catch (SecurityException | IllegalArgumentException ignored) {
            } catch (InterruptedException e) { cancel.cancel(); Thread.currentThread().interrupt(); }
            return freshLoc.get();
        }
        Handler mainHandler = new Handler(Looper.getMainLooper());
        LocationListener listener = new LocationListener() {
            @Override public void onLocationChanged(Location l) { freshLoc.set(l); latch.countDown(); }
            @Override public void onStatusChanged(String p, int s, Bundle b) {}
            @Override public void onProviderEnabled(String p) {}
            @Override public void onProviderDisabled(String p) {}
        };
        try {
            mainHandler.post(() -> {
                try { lm.requestSingleUpdate(provider, listener, Looper.getMainLooper()); }
                catch (SecurityException | IllegalArgumentException e) { latch.countDown(); }
            });
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        finally { mainHandler.post(() -> { try { lm.removeUpdates(listener); } catch (Exception ignored) {} }); }
        return freshLoc.get();
    }
}
