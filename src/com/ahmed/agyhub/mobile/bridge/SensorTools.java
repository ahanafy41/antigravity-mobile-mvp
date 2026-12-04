package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.HandlerThread;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class SensorTools {

    private final Context ctx;

    public SensorTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject listSensors() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return BridgeJson.err("SensorManager غير متاح.");
        JSONArray arr = new JSONArray();
        for (Sensor s : sm.getSensorList(Sensor.TYPE_ALL)) {
            arr.put(new JSONObject().put("type", s.getType()).put("alias", SensorTypeMapper.alias(s.getType()))
                    .put("name", s.getName()).put("vendor", s.getVendor())
                    .put("max_range", s.getMaximumRange()).put("resolution", s.getResolution())
                    .put("power_ma", s.getPower()));
        }
        return BridgeJson.ok().put("count", arr.length()).put("sensors", arr);
    }

    public JSONObject readSensor(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return BridgeJson.err("SensorManager غير متاح.");
        String key = args.optString("sensor", "accelerometer").trim().toLowerCase(Locale.US);
        long timeoutMs = BridgePolicy.clampLong(args.optLong("timeout_ms", 3000L), 500L, 10000L);
        int type = SensorTypeMapper.resolveType(key);
        if (type < 0) return BridgeJson.err("نوع الحساس غير معروف: " + key);
        Sensor sensor = sm.getDefaultSensor(type);
        if (sensor == null) return BridgeJson.err("الحساس غير متوفر على هذا الجهاز: " + key);

        AtomicReference<float[]> valsRef = new AtomicReference<>(null);
        AtomicReference<Integer> accRef = new AtomicReference<>(0);
        AtomicReference<Long> tsRef = new AtomicReference<>(0L);
        CountDownLatch latch = new CountDownLatch(1);
        HandlerThread ht = new HandlerThread("agy-sensor-read");
        ht.start();
        SensorEventListener listener = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                if (e != null && e.values != null && valsRef.get() == null) {
                    valsRef.set(e.values.clone()); accRef.set(e.accuracy); tsRef.set(e.timestamp); latch.countDown();
                }
            }
            @Override public void onAccuracyChanged(Sensor s, int a) {}
        };
        try {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, new Handler(ht.getLooper()));
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        finally { sm.unregisterListener(listener); ht.quitSafely(); }

        float[] vals = valsRef.get();
        if (vals == null) return BridgeJson.err("لم يتم استلام قراءة من الحساس خلال المهلة (" + timeoutMs + "ms).");
        JSONArray arr = new JSONArray();
        for (float v : vals) arr.put(v);
        JSONObject out = BridgeJson.ok().put("sensor", sensor.getName()).put("alias", SensorTypeMapper.alias(type))
                .put("type", type).put("values", arr).put("accuracy", accRef.get()).put("timestamp_ns", tsRef.get());
        if (type == Sensor.TYPE_LIGHT && vals.length >= 1) out.put("lux", vals[0]);
        else if (type == Sensor.TYPE_PROXIMITY && vals.length >= 1) out.put("distance_cm", vals[0]);
        else if (vals.length >= 3) out.put("x", vals[0]).put("y", vals[1]).put("z", vals[2]);
        return out;
    }
}
