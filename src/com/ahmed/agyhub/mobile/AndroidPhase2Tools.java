package com.ahmed.agyhub.mobile;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.Settings;
import android.util.Size;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Phase 2 Android Bridge tools:
 *  - android_sensor_list
 *  - android_sensor_read
 *  - android_mic_record
 *  - android_brightness
 *  - android_camera_photo
 */
public final class AndroidPhase2Tools {

    private final Context ctx;
    private final Object micLock = new Object();
    private MediaRecorder mediaRecorder = null;
    private String recordingFilePath = null;
    private long recordingStartMs = 0L;

    public AndroidPhase2Tools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public void shutdown() {
        synchronized (micLock) {
            stopRecorderLocked();
        }
    }

    // --- 1. Sensors ---
    public JSONObject listSensors() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return err("SensorManager غير متاح.");
        List<Sensor> list = sm.getSensorList(Sensor.TYPE_ALL);
        JSONArray arr = new JSONArray();
        for (Sensor s : list) {
            JSONObject obj = new JSONObject();
            obj.put("type", s.getType());
            obj.put("alias", sensorAlias(s.getType()));
            obj.put("name", s.getName());
            obj.put("vendor", s.getVendor());
            obj.put("max_range", s.getMaximumRange());
            obj.put("resolution", s.getResolution());
            obj.put("power_ma", s.getPower());
            arr.put(obj);
        }
        return ok().put("count", arr.length()).put("sensors", arr);
    }

    public JSONObject readSensor(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return err("SensorManager غير متاح.");

        String sensorKey = args.optString("sensor", "accelerometer").trim().toLowerCase(Locale.US);
        long timeoutMs = Math.max(500L, Math.min(10000L, args.optLong("timeout_ms", 3000L)));
        int type = resolveSensorType(sensorKey);
        if (type < 0) {
            return err("نوع الحساس غير معروف: " + sensorKey
                    + ". القيم المدعومة: accelerometer, gyroscope, light, proximity, magnetic_field, pressure, gravity, rotation_vector أو رقم النوع.");
        }
        Sensor sensor = sm.getDefaultSensor(type);
        if (sensor == null) {
            return err("الحساس غير متوفر على هذا الجهاز: " + sensorKey);
        }

        AtomicReference<float[]> valuesRef = new AtomicReference<>(null);
        AtomicReference<Integer> accRef = new AtomicReference<>(0);
        AtomicReference<Long> tsRef = new AtomicReference<>(0L);
        CountDownLatch latch = new CountDownLatch(1);

        HandlerThread ht = new HandlerThread("agy-sensor-read");
        ht.start();
        Handler h = new Handler(ht.getLooper());
        SensorEventListener listener = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                if (event != null && event.values != null && valuesRef.get() == null) {
                    valuesRef.set(event.values.clone());
                    accRef.set(event.accuracy);
                    tsRef.set(event.timestamp);
                    latch.countDown();
                }
            }

            @Override
            public void onAccuracyChanged(Sensor s, int accuracy) {}
        };

        try {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, h);
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            sm.unregisterListener(listener);
            ht.quitSafely();
        }

        float[] vals = valuesRef.get();
        if (vals == null) {
            return err("لم يتم استلام قراءة من الحساس خلال المهلة (" + timeoutMs + "ms).");
        }

        JSONArray arr = new JSONArray();
        for (float v : vals) arr.put(v);

        JSONObject out = ok()
                .put("sensor", sensor.getName())
                .put("alias", sensorAlias(type))
                .put("type", type)
                .put("values", arr)
                .put("accuracy", accRef.get())
                .put("timestamp_ns", tsRef.get());

        if (type == Sensor.TYPE_LIGHT && vals.length >= 1) {
            out.put("lux", vals[0]);
        } else if (type == Sensor.TYPE_PROXIMITY && vals.length >= 1) {
            out.put("distance_cm", vals[0]);
        } else if (vals.length >= 3 && (type == Sensor.TYPE_ACCELEROMETER
                || type == Sensor.TYPE_GYROSCOPE
                || type == Sensor.TYPE_MAGNETIC_FIELD
                || type == Sensor.TYPE_GRAVITY)) {
            out.put("x", vals[0]).put("y", vals[1]).put("z", vals[2]);
        }
        return out;
    }

    private static int resolveSensorType(String key) {
        switch (key) {
            case "accelerometer":
            case "accel":
                return Sensor.TYPE_ACCELEROMETER;
            case "gyroscope":
            case "gyro":
                return Sensor.TYPE_GYROSCOPE;
            case "light":
                return Sensor.TYPE_LIGHT;
            case "proximity":
                return Sensor.TYPE_PROXIMITY;
            case "magnetic":
            case "magnetic_field":
            case "magnetometer":
                return Sensor.TYPE_MAGNETIC_FIELD;
            case "pressure":
            case "barometer":
                return Sensor.TYPE_PRESSURE;
            case "gravity":
                return Sensor.TYPE_GRAVITY;
            case "rotation_vector":
            case "rotation":
                return Sensor.TYPE_ROTATION_VECTOR;
            default:
                try {
                    return Integer.parseInt(key);
                } catch (NumberFormatException e) {
                    return -1;
                }
        }
    }

    private static String sensorAlias(int type) {
        switch (type) {
            case Sensor.TYPE_ACCELEROMETER: return "accelerometer";
            case Sensor.TYPE_GYROSCOPE: return "gyroscope";
            case Sensor.TYPE_LIGHT: return "light";
            case Sensor.TYPE_PROXIMITY: return "proximity";
            case Sensor.TYPE_MAGNETIC_FIELD: return "magnetic_field";
            case Sensor.TYPE_PRESSURE: return "pressure";
            case Sensor.TYPE_GRAVITY: return "gravity";
            case Sensor.TYPE_ROTATION_VECTOR: return "rotation_vector";
            default: return "type_" + type;
        }
    }

    // --- 2. Microphone Recorder ---
    public JSONObject handleMicRecord(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            return permissionRequired(Manifest.permission.RECORD_AUDIO);
        }

        String action = args.optString("action", "status").trim().toLowerCase(Locale.US);
        synchronized (micLock) {
            if ("status".equals(action)) {
                boolean active = mediaRecorder != null;
                JSONObject out = ok().put("recording", active);
                if (active) {
                    out.put("file", recordingFilePath);
                    out.put("duration_ms", Math.max(0L, System.currentTimeMillis() - recordingStartMs));
                }
                return out;
            }

            if ("stop".equals(action)) {
                if (mediaRecorder == null) {
                    return err("لا يوجد تسجيل صوتي نشط حالياً.");
                }
                String savedPath = recordingFilePath;
                long durMs = Math.max(0L, System.currentTimeMillis() - recordingStartMs);
                stopRecorderLocked();
                long size = savedPath != null ? new File(savedPath).length() : 0L;
                return ok()
                        .put("recording", false)
                        .put("file", savedPath)
                        .put("size_bytes", size)
                        .put("duration_ms", durMs);
            }

            if ("start".equals(action)) {
                if (mediaRecorder != null) {
                    return err("يوجد تسجيل صوتي نشط بالفعل: " + recordingFilePath);
                }
                File outFile = resolveWritableOutputFile(
                        args.optString("output_path", ""),
                        "nexus_rec_" + System.currentTimeMillis() + ".m4a"
                );
                int maxSec = Math.max(5, Math.min(3600, args.optInt("max_duration_sec", 300)));
                try {
                    MediaRecorder mr = new MediaRecorder();
                    mr.setAudioSource(MediaRecorder.AudioSource.MIC);
                    mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                    mr.setAudioSamplingRate(44100);
                    mr.setAudioEncodingBitRate(128000);
                    mr.setMaxDuration(maxSec * 1000);
                    mr.setOutputFile(outFile.getAbsolutePath());
                    mr.prepare();
                    mr.start();
                    mediaRecorder = mr;
                    recordingFilePath = outFile.getAbsolutePath();
                    recordingStartMs = System.currentTimeMillis();
                    return ok()
                            .put("recording", true)
                            .put("file", recordingFilePath)
                            .put("max_duration_sec", maxSec);
                } catch (Exception e) {
                    stopRecorderLocked();
                    return err("تعذر بدء تسجيل الصوت: " + e.getMessage());
                }
            }

            return err("قيمة action غير صالحة. القيم المدعومة: start, stop, status");
        }
    }

    private void stopRecorderLocked() {
        if (mediaRecorder != null) {
            try {
                mediaRecorder.stop();
            } catch (RuntimeException ignored) {
            }
            try {
                mediaRecorder.reset();
                mediaRecorder.release();
            } catch (RuntimeException ignored) {
            }
            mediaRecorder = null;
        }
        recordingFilePath = null;
        recordingStartMs = 0L;
    }

    // --- 3. Screen Brightness ---
    public JSONObject handleBrightness(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        boolean hasWrite = args.has("level") || args.has("percent") || args.has("mode");
        if (hasWrite) {
            if (!Settings.System.canWrite(ctx)) {
                return permissionRequired(Manifest.permission.WRITE_SETTINGS);
            }
            try {
                String mode = args.optString("mode", "").trim().toLowerCase(Locale.US);
                if ("auto".equals(mode)) {
                    Settings.System.putInt(ctx.getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
                } else {
                    Settings.System.putInt(ctx.getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    if (args.has("percent") || args.has("level")) {
                        int val;
                        if (args.has("percent")) {
                            int pct = Math.max(0, Math.min(100, args.optInt("percent", 50)));
                            val = Math.round((pct / 100f) * 255f);
                        } else {
                            val = Math.max(0, Math.min(255, args.optInt("level", 128)));
                        }
                        Settings.System.putInt(ctx.getContentResolver(),
                                Settings.System.SCREEN_BRIGHTNESS, val);
                    }
                }
            } catch (Exception e) {
                return err("تعذر ضبط السطوع: " + e.getMessage());
            }
        }

        int curLevel = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
        int curModeInt = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        String curMode = (curModeInt == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) ? "auto" : "manual";
        int curPct = curLevel >= 0 ? Math.round((curLevel * 100f) / 255f) : -1;

        return ok()
                .put("level", curLevel)
                .put("percent", curPct)
                .put("mode", curMode)
                .put("can_write", Settings.System.canWrite(ctx));
    }

    // --- 4. Headless Camera2 Still Photo Capture ---
    public JSONObject capturePhoto(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        if (ctx.checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            return permissionRequired(Manifest.permission.CAMERA);
        }

        CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return err("CameraManager غير متاح.");

        String facingStr = args.optString("facing", "back").trim().toLowerCase(Locale.US);
        int wantFacing = "front".equals(facingStr)
                ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        long timeoutMs = Math.max(3000L, Math.min(20000L, args.optLong("timeout_ms", 10000L)));

        String camId = null;
        Size jpegSize = new Size(1280, 720);
        try {
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics chars = cm.getCameraCharacteristics(id);
                Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == wantFacing) {
                    camId = id;
                    StreamConfigurationMap map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if (map != null) {
                        Size[] sizes = map.getOutputSizes(ImageFormat.JPEG);
                        if (sizes != null && sizes.length > 0) {
                            jpegSize = pickReasonableJpegSize(sizes);
                        }
                    }
                    break;
                }
            }
        } catch (Exception e) {
            return err("تعذر قراءة خصائص الكاميرا: " + e.getMessage());
        }
        if (camId == null) {
            return err("الكاميرا المطلوبة (" + facingStr + ") غير متاحة على هذا الجهاز.");
        }

        File outFile = resolveWritableOutputFile(
                args.optString("output_path", ""),
                "nexus_photo_" + System.currentTimeMillis() + ".jpg"
        );

        HandlerThread ht = new HandlerThread("agy-cam-capture");
        ht.start();
        Handler camHandler = new Handler(ht.getLooper());

        CountDownLatch doneLatch = new CountDownLatch(1);
        AtomicReference<String> errorRef = new AtomicReference<>(null);
        AtomicReference<CameraDevice> devRef = new AtomicReference<>(null);
        AtomicReference<byte[]> jpegRef = new AtomicReference<>(null);

        ImageReader reader = ImageReader.newInstance(jpegSize.getWidth(), jpegSize.getHeight(), ImageFormat.JPEG, 2);
        reader.setOnImageAvailableListener(r -> {
            try (Image img = r.acquireLatestImage()) {
                if (img != null && jpegRef.get() == null) {
                    ByteBuffer buf = img.getPlanes()[0].getBuffer();
                    byte[] bytes = new byte[buf.remaining()];
                    buf.get(bytes);
                    jpegRef.set(bytes);
                    doneLatch.countDown();
                }
            } catch (Exception e) {
                errorRef.set("فشل قراءة الصورة: " + e.getMessage());
                doneLatch.countDown();
            }
        }, camHandler);

        try {
            cm.openCamera(camId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    devRef.set(camera);
                    try {
                        camera.createCaptureSession(
                                Collections.singletonList(reader.getSurface()),
                                new CameraCaptureSession.StateCallback() {
                                    @Override
                                    public void onConfigured(CameraCaptureSession session) {
                                        try {
                                            CaptureRequest.Builder req = camera.createCaptureRequest(
                                                    CameraDevice.TEMPLATE_STILL_CAPTURE);
                                            req.addTarget(reader.getSurface());
                                            req.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                            req.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                                            req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                            session.capture(req.build(), null, camHandler);
                                        } catch (Exception e) {
                                            errorRef.set("فشل التقاط الصورة: " + e.getMessage());
                                            doneLatch.countDown();
                                        }
                                    }

                                    @Override
                                    public void onConfigureFailed(CameraCaptureSession session) {
                                        errorRef.set("فشل تهيئة جلسة الكاميرا.");
                                        doneLatch.countDown();
                                    }
                                },
                                camHandler
                        );
                    } catch (Exception e) {
                        errorRef.set("فشل إنشاء جلسة الكاميرا: " + e.getMessage());
                        doneLatch.countDown();
                    }
                }

                @Override
                public void onDisconnected(CameraDevice camera) {
                    errorRef.set("تم فصل الكاميرا.");
                    doneLatch.countDown();
                }

                @Override
                public void onError(CameraDevice camera, int error) {
                    errorRef.set("خطأ في الكاميرا (كود " + error + ").");
                    doneLatch.countDown();
                }
            }, camHandler);

            boolean completed = doneLatch.await(timeoutMs, TimeUnit.MILLISECONDS);
            if (!completed && jpegRef.get() == null && errorRef.get() == null) {
                errorRef.set("انتهت مهلة التقاط الصورة (" + timeoutMs + "ms).");
            }
        } catch (SecurityException se) {
            return permissionRequired(Manifest.permission.CAMERA);
        } catch (Exception e) {
            errorRef.set("تعذر فتح الكاميرا: " + e.getMessage());
        } finally {
            CameraDevice dev = devRef.get();
            if (dev != null) {
                try {
                    dev.close();
                } catch (Exception ignored) {
                }
            }
            try {
                reader.close();
            } catch (Exception ignored) {
            }
            ht.quitSafely();
        }

        if (errorRef.get() != null) {
            return err(errorRef.get());
        }
        byte[] jpeg = jpegRef.get();
        if (jpeg == null || jpeg.length == 0) {
            return err("لم يتم التقاط بيانات صورة.");
        }

        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(jpeg);
        } catch (IOException e) {
            return err("تعذر حفظ الصورة في " + outFile.getAbsolutePath() + ": " + e.getMessage());
        }

        return ok()
                .put("file", outFile.getAbsolutePath())
                .put("size_bytes", jpeg.length)
                .put("width", jpegSize.getWidth())
                .put("height", jpegSize.getHeight())
                .put("facing", facingStr)
                .put("camera_id", camId);
    }

    private static Size pickReasonableJpegSize(Size[] sizes) {
        Size best = sizes[0];
        for (Size s : sizes) {
            if (s.getWidth() <= 1920 && s.getHeight() <= 1080) {
                if (best.getWidth() > 1920 || (s.getWidth() * s.getHeight() > best.getWidth() * best.getHeight())) {
                    best = s;
                }
            }
        }
        return best;
    }

    private File resolveWritableOutputFile(String requestedPath, String defaultFilename) {
        String p = requestedPath == null ? "" : requestedPath.trim();
        if (!p.isEmpty()) {
            if (p.startsWith("/root/")) {
                File f = new File(LinuxEnv.getRootfsDir(ctx), p.substring(1));
                if (f.getParentFile() != null) {
                    //noinspection ResultOfMethodCallIgnored
                    f.getParentFile().mkdirs();
                }
                return f;
            }
            File f = new File(p);
            if (f.getParentFile() != null) {
                //noinspection ResultOfMethodCallIgnored
                f.getParentFile().mkdirs();
            }
            return f;
        }
        File dl = new File(Environment.getExternalStorageDirectory(), "Download");
        if (dl.exists() && dl.canWrite()) {
            return new File(dl, defaultFilename);
        }
        return new File(ctx.getCacheDir(), defaultFilename);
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
