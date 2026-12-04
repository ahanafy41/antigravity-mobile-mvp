package com.ahmed.agyhub.mobile.bridge;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import com.ahmed.agyhub.mobile.core.BridgePolicy;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.util.Locale;

public final class MicRecorderTool {
    private final Context ctx;
    private final Object micLock = new Object();
    private MediaRecorder mediaRecorder = null;
    private String recordingFilePath = null;
    private long recordingStartMs = 0L;

    public MicRecorderTool(Context ctx) { this.ctx = ctx.getApplicationContext(); }

    public void shutdown() { synchronized (micLock) { stopRecorderLocked(); } }

    public JSONObject handleMicRecord(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE))
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return BridgeJson.permissionRequired(Manifest.permission.RECORD_AUDIO);
        String action = args.optString("action", "status").trim().toLowerCase(Locale.US);
        synchronized (micLock) {
            if ("status".equals(action)) {
                boolean active = mediaRecorder != null;
                JSONObject out = BridgeJson.ok().put("recording", active);
                if (active) out.put("file", recordingFilePath).put("duration_ms", Math.max(0L, System.currentTimeMillis() - recordingStartMs));
                return out;
            }
            if ("stop".equals(action)) {
                if (mediaRecorder == null) return BridgeJson.err("لا يوجد تسجيل صوتي نشط حالياً.");
                String savedPath = recordingFilePath;
                long durMs = Math.max(0L, System.currentTimeMillis() - recordingStartMs);
                stopRecorderLocked();
                long size = savedPath != null ? new File(savedPath).length() : 0L;
                return BridgeJson.ok().put("recording", false).put("file", savedPath).put("size_bytes", size).put("duration_ms", durMs);
            }
            if ("start".equals(action)) {
                if (mediaRecorder != null) return BridgeJson.err("يوجد تسجيل صوتي نشط بالفعل: " + recordingFilePath);
                return startRecordingLocked(args);
            }
            return BridgeJson.err("قيمة action غير صالحة. القيم المدعومة: start, stop, status");
        }
    }

    private JSONObject startRecordingLocked(JSONObject args) throws JSONException {
        File outFile = BridgeOutputFileResolver.resolve(
                ctx, args.optString("output_path", ""), "agy_rec_" + System.currentTimeMillis() + ".m4a");
        int maxSec = BridgePolicy.clampInt(args.optInt("max_duration_sec", 300), 5, 3600);
        try {
            MediaRecorder mr = new MediaRecorder();
            mr.setAudioSource(MediaRecorder.AudioSource.MIC);
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mr.setAudioSamplingRate(44100); mr.setAudioEncodingBitRate(128000);
            mr.setMaxDuration(maxSec * 1000); mr.setOutputFile(outFile.getAbsolutePath());
            mr.prepare(); mr.start();
            mediaRecorder = mr; recordingFilePath = outFile.getAbsolutePath(); recordingStartMs = System.currentTimeMillis();
            return BridgeJson.ok().put("recording", true).put("file", recordingFilePath).put("max_duration_sec", maxSec);
        } catch (Exception e) { stopRecorderLocked(); return BridgeJson.err("تعذر بدء تسجيل الصوت: " + e.getMessage()); }
    }

    private void stopRecorderLocked() {
        if (mediaRecorder != null) {
            try { mediaRecorder.stop(); } catch (RuntimeException ignored) {}
            try { mediaRecorder.reset(); mediaRecorder.release(); } catch (RuntimeException ignored) {}
            mediaRecorder = null;
        }
        recordingFilePath = null; recordingStartMs = 0L;
    }
}
