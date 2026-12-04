package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

public final class VolumeToastTools {

    private final Context ctx;

    public VolumeToastTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject handleVolume(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير والصوت معطّلة من إعدادات جسر أندرويد.");
        }
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return BridgeJson.err("AudioManager غير متاح.");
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
        if (streamType < 0) return BridgeJson.err("نوع الصوت غير معروف. القيم المدعومة: media, ring, alarm, notification, all");

        if (hasSet) {
            int max = am.getStreamMaxVolume(streamType);
            int target = args.has("percent")
                    ? Math.round((BridgePolicy.clampInt(args.optInt("percent", 50), 0, 100) / 100f) * max)
                    : BridgePolicy.clampInt(args.optInt("level", max / 2), 0, max);
            try { am.setStreamVolume(streamType, target, 0); }
            catch (SecurityException e) { return BridgeJson.err("تعذر تغيير مستوى الصوت بسبب عدم الإزعاج: " + e.getMessage()); }
        }
        return BridgeJson.ok().put("stream", streamName).put("volume", readStreamInfo(am, streamType));
    }

    private static JSONObject readStreamInfo(AudioManager am, int streamType) throws JSONException {
        int cur = am.getStreamVolume(streamType);
        int max = am.getStreamMaxVolume(streamType);
        return new JSONObject().put("level", cur).put("max", max).put("percent", max > 0 ? Math.round((cur * 100f) / max) : 0);
    }

    private static int mapStream(String name) {
        switch (name) {
            case "media": case "music": return AudioManager.STREAM_MUSIC;
            case "ring": return AudioManager.STREAM_RING;
            case "alarm": return AudioManager.STREAM_ALARM;
            case "notification": return AudioManager.STREAM_NOTIFICATION;
            default: return -1;
        }
    }

    public JSONObject handleWakeLock(JSONObject args) throws JSONException {
        if (args.has("enabled")) {
            boolean enabled = args.optBoolean("enabled", true);
            HubService.setWakeLockPreferred(ctx, enabled);
            Intent i = new Intent(ctx, HubService.class);
            i.setAction(HubService.ACTION_SET_WAKELOCK);
            i.putExtra(HubService.EXTRA_ENABLED, enabled);
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
            return BridgeJson.ok().put("requested", enabled).put("wakelock_preferred", enabled);
        }
        return BridgeJson.ok().put("wakelock_active", HubService.wakeLockActive)
                .put("wakelock_preferred", HubService.isWakeLockPreferred(ctx));
    }

    public JSONObject showToast(JSONObject args) throws JSONException {
        String message = args.optString("message", "").trim();
        if (message.isEmpty()) return BridgeJson.err("يجب تمرير نص الرسالة في الحقل message.");
        int dur = args.optBoolean("long_duration", false) ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT;
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(ctx, message, dur).show());
        return BridgeJson.ok().put("shown", true).put("message", message);
    }
}
