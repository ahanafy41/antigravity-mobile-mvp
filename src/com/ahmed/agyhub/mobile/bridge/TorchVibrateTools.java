package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class TorchVibrateTools {

    private final Context ctx;

    public TorchVibrateTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject setTorch(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        boolean enabled = args.optBoolean("enabled", true);
        CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return BridgeJson.err("CameraManager غير متاح على هذا الجهاز.");
        synchronized (CameraLockHolder.CAMERA_LOCK) {
            try {
                String targetId = null;
                for (String id : cm.getCameraIdList()) {
                    CameraCharacteristics chars = cm.getCameraCharacteristics(id);
                    if (Boolean.TRUE.equals(chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                        targetId = id;
                        Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
                        if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) break;
                    }
                }
                if (targetId == null) return BridgeJson.err("لا يوجد فلاش متاح على هذا الجهاز.");
                cm.setTorchMode(targetId, enabled);
                return BridgeJson.ok().put("enabled", enabled).put("camera_id", targetId);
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
        if (vibrator == null || !vibrator.hasVibrator()) return BridgeJson.err("محرك الاهتزاز غير متاح على هذا الجهاز.");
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
}
