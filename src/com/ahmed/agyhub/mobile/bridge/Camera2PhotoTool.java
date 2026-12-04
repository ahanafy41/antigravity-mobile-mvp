package com.ahmed.agyhub.mobile.bridge;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import com.ahmed.agyhub.mobile.core.BridgePolicy;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class Camera2PhotoTool {
    private final Context ctx;
    public Camera2PhotoTool(Context ctx) { this.ctx = ctx.getApplicationContext(); }

    public JSONObject capturePhoto(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE))
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        if (ctx.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            return BridgeJson.permissionRequired(Manifest.permission.CAMERA);
        CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return BridgeJson.err("CameraManager غير متاح.");
        String facingStr = args.optString("facing", "back").trim().toLowerCase(Locale.US);
        int wantFacing = "front".equals(facingStr) ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        long timeoutMs = BridgePolicy.clampLong(args.optLong("timeout_ms", 12000L), 3000L, 25000L);
        synchronized (CameraLockHolder.CAMERA_LOCK) { return captureLocked(cm, facingStr, wantFacing, timeoutMs, args.optString("output_path", "")); }
    }

    private JSONObject captureLocked(CameraManager cm, String facingStr, int wantFacing, long timeoutMs, String reqOut) throws JSONException {
        String camId = null; Size jpegSize = new Size(1280, 720); Size prevSize = new Size(640, 480);
        int orient = wantFacing == CameraCharacteristics.LENS_FACING_FRONT ? 270 : 90;
        try {
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics c = cm.getCameraCharacteristics(id); Integer f = c.get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == wantFacing) {
                    camId = id; Integer o = c.get(CameraCharacteristics.SENSOR_ORIENTATION); if (o != null) orient = o;
                    StreamConfigurationMap map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if (map != null) {
                        jpegSize = CameraSizePicker.pickJpegSize(map.getOutputSizes(ImageFormat.JPEG), jpegSize);
                        prevSize = CameraSizePicker.pickPreviewSize(map.getOutputSizes(ImageFormat.YUV_420_888), prevSize);
                    }
                    break;
                }
            }
        } catch (Exception e) { return BridgeJson.err("تعذر قراءة خصائص الكاميرا: " + e.getMessage()); }
        if (camId == null) return BridgeJson.err("الكاميرا المطلوبة (" + facingStr + ") غير متاحة.");
        return runSession(cm, camId, facingStr, jpegSize, prevSize, orient, timeoutMs, reqOut);
    }

    private JSONObject runSession(CameraManager cm, String camId, String facingStr, Size jpegSize, Size prevSize,
                                  int orient, long timeoutMs, String reqOut) throws JSONException {
        File outFile = BridgeOutputFileResolver.resolve(ctx, reqOut, "agy_photo_" + System.currentTimeMillis() + ".jpg");
        HandlerThread ht = new HandlerThread("agy-cam-capture"); ht.start(); Handler camHandler = new Handler(ht.getLooper());
        CountDownLatch done = new CountDownLatch(1); AtomicReference<String> errRef = new AtomicReference<>(null);
        AtomicReference<CameraDevice> devRef = new AtomicReference<>(null); AtomicReference<CameraCaptureSession> sessRef = new AtomicReference<>(null);
        AtomicReference<byte[]> jpegRef = new AtomicReference<>(null); AtomicInteger warmup = new AtomicInteger(0);
        ImageReader prevR = ImageReader.newInstance(prevSize.getWidth(), prevSize.getHeight(), ImageFormat.YUV_420_888, 2);
        prevR.setOnImageAvailableListener(r -> { try (Image i = r.acquireLatestImage()) {} catch (Exception ignored) {} }, camHandler);
        ImageReader jpegR = ImageReader.newInstance(jpegSize.getWidth(), jpegSize.getHeight(), ImageFormat.JPEG, 2);
        jpegR.setOnImageAvailableListener(r -> {
            try (Image img = r.acquireLatestImage()) {
                if (img != null && jpegRef.get() == null) {
                    ByteBuffer buf = img.getPlanes()[0].getBuffer(); byte[] b = new byte[buf.remaining()]; buf.get(b); jpegRef.set(b); done.countDown();
                }
            } catch (Exception e) { errRef.set("فشل قراءة الصورة: " + e.getMessage()); done.countDown(); }
        }, camHandler);
        try {
            Camera2SessionRunner.openAndCapture(cm, camId, orient, prevR, jpegR, camHandler, done, errRef, devRef, sessRef, warmup);
            if (!done.await(timeoutMs, TimeUnit.MILLISECONDS) && jpegRef.get() == null && errRef.get() == null)
                errRef.set("انتهت مهلة التقاط الصورة (" + timeoutMs + "ms).");
        } catch (SecurityException se) { return BridgeJson.permissionRequired(Manifest.permission.CAMERA); }
        catch (Exception e) { errRef.set("تعذر فتح الكاميرا: " + e.getMessage()); }
        finally {
            try { if (sessRef.get() != null) sessRef.get().close(); } catch (Exception ignored) {}
            try { if (devRef.get() != null) devRef.get().close(); } catch (Exception ignored) {}
            try { jpegR.close(); prevR.close(); } catch (Exception ignored) {} ht.quitSafely();
        }
        if (errRef.get() != null) return BridgeJson.err(errRef.get());
        byte[] jpeg = jpegRef.get(); if (jpeg == null || jpeg.length == 0) return BridgeJson.err("لم يتم التقاط بيانات صورة.");
        try (FileOutputStream fos = new FileOutputStream(outFile)) { fos.write(jpeg); }
        catch (IOException e) { return BridgeJson.err("تعذر حفظ الصورة: " + e.getMessage()); }
        return BridgeJson.ok().put("file", outFile.getAbsolutePath()).put("size_bytes", jpeg.length).put("width", jpegSize.getWidth())
                .put("height", jpegSize.getHeight()).put("orientation_deg", orient).put("warmup_frames", warmup.get()).put("facing", facingStr).put("camera_id", camId);
    }
}
