package com.ahmed.agyhub.mobile.bridge;

import android.Manifest;
import android.content.Context;
import android.provider.Settings;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

public final class BrightnessTool {

    private final Context ctx;

    public BrightnessTool(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject handleBrightness(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        if (args.has("level") || args.has("percent") || args.has("mode")) {
            if (!Settings.System.canWrite(ctx)) {
                return BridgeJson.permissionRequired(Manifest.permission.WRITE_SETTINGS);
            }
            try {
                String mode = args.optString("mode", "").trim().toLowerCase(Locale.US);
                if ("auto".equals(mode)) {
                    Settings.System.putInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
                } else {
                    Settings.System.putInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    if (args.has("percent") || args.has("level")) {
                        int val = args.has("percent")
                                ? Math.round((BridgePolicy.clampInt(args.optInt("percent", 50), 0, 100) / 100f) * 255f)
                                : BridgePolicy.clampInt(args.optInt("level", 128), 0, 255);
                        Settings.System.putInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, val);
                    }
                }
            } catch (Exception e) {
                return BridgeJson.err("تعذر ضبط السطوع: " + e.getMessage());
            }
        }
        int curLevel = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
        int curMode = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        int curPct = curLevel >= 0 ? Math.round((curLevel * 100f) / 255f) : -1;
        return BridgeJson.ok().put("level", curLevel).put("percent", curPct)
                .put("mode", curMode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC ? "auto" : "manual")
                .put("can_write", Settings.System.canWrite(ctx));
    }
}
