package com.ahmed.agyhub.mobile.bridge;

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
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.Settings;
import android.util.Size;

import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Phase 2 Android Bridge tools: sensors, mic recorder, screen brightness, and
 * Camera2 still photo capture (with AE/AF warmup frames, JPEG_ORIENTATION, and shared CAMERA_LOCK).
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

    public JSONObject listSensors() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return BridgeJson.err("SensorManager غير متاح.");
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
        return BridgeJson.ok().put("count", arr.length()).put("sensors", arr);
    }

    public JSONObject readSensor(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return BridgeJson.err("SensorManager غير متاح.");

        String sensorKey = args.optString("sensor", "accelerometer").trim().toLowerCase(Locale.US);
        long timeoutMs = BridgePolicy.clampLong(args.optLong("timeout_ms", 3000L), 500L, 10000L);
        int type = resolveSensorType(sensorKey);
        if (type < 0) {
            return BridgeJson.err("نوع الحساس غير معروف: " + sensorKey);
        }
        Sensor sensor = sm.getDefaultSensor(type);
        if (sensor == null) {
            return BridgeJson.err("الحساس غير متوفر على هذا الجهاز: " + sensorKey);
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
            return BridgeJson.err("لم يتم استلام قراءة من الحساس خلال المهلة (" + timeoutMs + "ms).");
        }

        JSONArray arr = new JSONArray();
        for (float v : vals) arr.put(v);

        JSONObject out = BridgeJson.ok()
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

    public JSONObject handleMicRecord(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            return BridgeJson.permissionRequired(Manifest.permission.RECORD_AUDIO);
        }

        String action = args.optString("action", "status").trim().toLowerCase(Locale.US);
        synchronized (micLock) {
            if ("status".equals(action)) {
                boolean active = mediaRecorder != null;
                JSONObject out = BridgeJson.ok().put("recording", active);
                if (active) {
                    out.put("file", recordingFilePath);
                    out.put("duration_ms", Math.max(0L, System.currentTimeMillis() - recordingStartMs));
                }
                return out;
            }
            if ("stop".equals(action)) {
                if (mediaRecorder == null) {
                    return BridgeJson.err("لا يوجد تسجيل صوتي نشط حالياً.");
                }
                String savedPath = recordingFilePath;
                long durMs = Math.max(0L, System.currentTimeMillis() - recordingStartMs);
                stopRecorderLocked();
                long size = savedPath != null ? new File(savedPath).length() : 0L;
                return BridgeJson.ok()
                        .put("recording", false)
                        .put("file", savedPath)
                        .put("size_bytes", size)
                        .put("duration_ms", durMs);
            }
            if ("start".equals(action)) {
                if (mediaRecorder != null) {
                    return BridgeJson.err("يوجد تسجيل صوتي نشط بالفعل: " + recordingFilePath);
                }
                File outFile = resolveWritableOutputFile(
                        args.optString("output_path", ""),
                        "nexus_rec_" + System.currentTimeMillis() + ".m4a"
                );
                int maxSec = BridgePolicy.clampInt(args.optInt("max_duration_sec", 300), 5, 3600);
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
                    return BridgeJson.ok()
                            .put("recording", true)
                            .put("file", recordingFilePath)
                            .put("max_duration_sec", maxSec);
                } catch (Exception e) {
                    stopRecorderLocked();
                    return BridgeJson.err("تعذر بدء تسجيل الصوت: " + e.getMessage());
                }
            }
            return BridgeJson.err("قيمة action غير صالحة. القيم المدعومة: start, stop, status");
        }
    }

    public JSONObject handleBrightness(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        boolean hasWrite = args.has("level") || args.has("percent") || args.has("mode");
        if (hasWrite) {
            if (!Settings.System.canWrite(ctx)) {
                return BridgeJson.permissionRequired(Manifest.permission.WRITE_SETTINGS);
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
                        int val = args.has("percent")
                                ? Math.round((BridgePolicy.clampInt(args.optInt("percent", 50), 0, 100) / 100f) * 255f)
                                : BridgePolicy.clampInt(args.optInt("level", 128), 0, 255);
                        Settings.System.putInt(ctx.getContentResolver(),
                                Settings.System.SCREEN_BRIGHTNESS, val);
                    }
                }
            } catch (Exception e) {
                return BridgeJson.err("تعذر ضبط السطوع: " + e.getMessage());
            }
        }

        int curLevel = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
        int curModeInt = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        String curMode = (curModeInt == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) ? "auto" : "manual";
        int curPct = curLevel >= 0 ? Math.round((curLevel * 100f) / 255f) : -1;

        return BridgeJson.ok()
                .put("level", curLevel)
                .put("percent", curPct)
                .put("mode", curMode)
                .put("can_write", Settings.System.canWrite(ctx));
    }

    public JSONObject capturePhoto(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_HARDWARE)) {
            return BridgeJson.err("أدوات الهاردوير معطّلة من إعدادات جسر أندرويد.");
        }
        if (ctx.checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            return BridgeJson.permissionRequired(Manifest.permission.CAMERA);
        }

        CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return BridgeJson.err("CameraManager غير متاح.");

        String facingStr = args.optString("facing", "back").trim().toLowerCase(Locale.US);
        int wantFacing = "front".equals(facingStr)
                ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        long timeoutMs = BridgePolicy.clampLong(args.optLong("timeout_ms", 12000L), 3000L, 25000L);

        synchronized (AndroidHardwareTools.CAMERA_LOCK) {
            return capturePhotoLocked(cm, facingStr, wantFacing, timeoutMs, args.optString("output_path", ""));
        }
    }

    private JSONObject capturePhotoLocked(CameraManager cm, String facingStr, int wantFacing,
                                          long timeoutMs, String requestedOut) throws JSONException {
        String camId = null;
        Size jpegSize = new Size(1280, 720);
        Size previewSize = new Size(640, 480);
        int sensorOrientation = wantFacing == CameraCharacteristics.LENS_FACING_FRONT ? 270 : 90;

        try {
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics chars = cm.getCameraCharacteristics(id);
                Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == wantFacing) {
                    camId = id;
                    Integer orient = chars.get(CameraCharacteristics.SENSOR_ORIENTATION);
                    if (orient != null) sensorOrientation = orient;
                    StreamConfigurationMap map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if (map != null) {
                        Size[] jpegSizes = map.getOutputSizes(ImageFormat.JPEG);
                        if (jpegSizes != null && jpegSizes.length > 0) {
                            jpegSize = pickReasonableJpegSize(jpegSizes);
                        }
                        Size[] yuvSizes = map.getOutputSizes(ImageFormat.YUV_420_888);
                        if (yuvSizes != null && yuvSizes.length > 0) {
                            previewSize = pickSmallPreviewSize(yuvSizes);
                        }
                    }
                    break;
                }
            }
        } catch (Exception e) {
            return BridgeJson.err("تعذر قراءة خصائص الكاميرا: " + e.getMessage());
        }
        if (camId == null) {
            return BridgeJson.err("الكاميرا المطلوبة (" + facingStr + ") غير متاحة على هذا الجهاز.");
        }

        final int jpegOrientation = sensorOrientation;
        File outFile = resolveWritableOutputFile(requestedOut, "nexus_photo_" + System.currentTimeMillis() + ".jpg");

        HandlerThread ht = new HandlerThread("agy-cam-capture");
        ht.start();
        Handler camHandler = new Handler(ht.getLooper());

        CountDownLatch doneLatch = new CountDownLatch(1);
        AtomicReference<String> errorRef = new AtomicReference<>(null);
        AtomicReference<CameraDevice> devRef = new AtomicReference<>(null);
        AtomicReference<CameraCaptureSession> sessRef = new AtomicReference<>(null);
        AtomicReference<byte[]> jpegRef = new AtomicReference<>(null);
        AtomicInteger warmupFrames = new AtomicInteger(0);
        AtomicBoolean stillTriggered = new AtomicBoolean(false);

        ImageReader previewReader = ImageReader.newInstance(
                previewSize.getWidth(), previewSize.getHeight(), ImageFormat.YUV_420_888, 2);
        previewReader.setOnImageAvailableListener(r -> {
            try (Image img = r.acquireLatestImage()) {
                // Drain warmup preview buffers so AE/AF pipeline never stalls.
            } catch (Exception ignored) {
            }
        }, camHandler);

        ImageReader jpegReader = ImageReader.newInstance(
                jpegSize.getWidth(), jpegSize.getHeight(), ImageFormat.JPEG, 2);
        jpegReader.setOnImageAvailableListener(r -> {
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
                                Arrays.asList(previewReader.getSurface(), jpegReader.getSurface()),
                                new CameraCaptureSession.StateCallback() {
                                    @Override
                                    public void onConfigured(CameraCaptureSession session) {
                                        sessRef.set(session);
                                        Runnable fireStill = () -> {
                                            if (!stillTriggered.compareAndSet(false, true)) return;
                                            try {
                                                try {
                                                    session.stopRepeating();
                                                } catch (Exception ignored) {
                                                }
                                                CaptureRequest.Builder still = camera.createCaptureRequest(
                                                        CameraDevice.TEMPLATE_STILL_CAPTURE);
                                                still.addTarget(jpegReader.getSurface());
                                                still.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                                still.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                                                still.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                                still.set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation);
                                                session.capture(still.build(), null, camHandler);
                                            } catch (Exception e) {
                                                errorRef.set("فشل التقاط الصورة: " + e.getMessage());
                                                doneLatch.countDown();
                                            }
                                        };

                                        try {
                                            CaptureRequest.Builder preview = camera.createCaptureRequest(
                                                    CameraDevice.TEMPLATE_PREVIEW);
                                            preview.addTarget(previewReader.getSurface());
                                            preview.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                            preview.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                                            preview.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                            session.setRepeatingRequest(preview.build(), new CameraCaptureSession.CaptureCallback() {
                                                @Override
                                                public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest req,
                                                                               TotalCaptureResult result) {
                                                    int count = warmupFrames.incrementAndGet();
                                                    Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
                                                    boolean aeReady = aeState == null
                                                            || aeState == CaptureResult.CONTROL_AE_STATE_CONVERGED
                                                            || aeState == CaptureResult.CONTROL_AE_STATE_LOCKED
                                                            || aeState == CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED;
                                                    if ((count >= 6 && aeReady) || count >= 18) {
                                                        fireStill.run();
                                                    }
                                                }
                                            }, camHandler);
                                            camHandler.postDelayed(fireStill, 900L);
                                        } catch (Exception e) {
                                            fireStill.run();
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
            return BridgeJson.permissionRequired(Manifest.permission.CAMERA);
        } catch (Exception e) {
            errorRef.set("تعذر فتح الكاميرا: " + e.getMessage());
        } finally {
            CameraCaptureSession sess = sessRef.get();
            if (sess != null) {
                try {
                    sess.close();
                } catch (Exception ignored) {
                }
            }
            CameraDevice dev = devRef.get();
            if (dev != null) {
                try {
                    dev.close();
                } catch (Exception ignored) {
                }
            }
            try {
                jpegReader.close();
            } catch (Exception ignored) {
            }
            try {
                previewReader.close();
            } catch (Exception ignored) {
            }
            ht.quitSafely();
        }

        if (errorRef.get() != null) {
            return BridgeJson.err(errorRef.get());
        }
        byte[] jpeg = jpegRef.get();
        if (jpeg == null || jpeg.length == 0) {
            return BridgeJson.err("لم يتم التقاط بيانات صورة.");
        }

        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(jpeg);
        } catch (IOException e) {
            return BridgeJson.err("تعذر حفظ الصورة في " + outFile.getAbsolutePath() + ": " + e.getMessage());
        }

        return BridgeJson.ok()
                .put("file", outFile.getAbsolutePath())
                .put("size_bytes", jpeg.length)
                .put("width", jpegSize.getWidth())
                .put("height", jpegSize.getHeight())
                .put("orientation_deg", jpegOrientation)
                .put("warmup_frames", warmupFrames.get())
                .put("facing", facingStr)
                .put("camera_id", camId);
    }

    public void appendSchemas(JSONArray tools) throws JSONException {
        tools.put(BridgeJson.makeToolSchema(
                "android_sensor_list",
                "List all available hardware sensors on the Android device.",
                new JSONObject(), new JSONArray()
        ));

        JSONObject sensorReadProps = new JSONObject();
        sensorReadProps.put("sensor", new JSONObject().put("type", "string")
                .put("description", "accelerometer, gyroscope, light, proximity, magnetic_field, pressure, gravity, rotation_vector, or numeric type"));
        sensorReadProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (500..10000, default 3000)"));
        tools.put(BridgeJson.makeToolSchema(
                "android_sensor_read",
                "Read an instantaneous value from an Android hardware sensor.",
                sensorReadProps, new JSONArray().put("sensor")
        ));

        JSONObject micProps = new JSONObject();
        micProps.put("action", new JSONObject().put("type", "string").put("description", "start, stop, or status"));
        micProps.put("output_path", new JSONObject().put("type", "string").put("description", "Optional .m4a output path"));
        micProps.put("max_duration_sec", new JSONObject().put("type", "integer").put("description", "Max duration in seconds (5..3600, default 300)"));
        tools.put(BridgeJson.makeToolSchema(
                "android_mic_record",
                "Start, stop, or inspect microphone audio recording (.m4a).",
                micProps, new JSONArray().put("action")
        ));

        JSONObject brightProps = new JSONObject();
        brightProps.put("level", new JSONObject().put("type", "integer").put("description", "Optional raw brightness 0..255"));
        brightProps.put("percent", new JSONObject().put("type", "integer").put("description", "Optional brightness percentage 0..100"));
        brightProps.put("mode", new JSONObject().put("type", "string").put("description", "Optional mode: manual or auto"));
        tools.put(BridgeJson.makeToolSchema(
                "android_brightness",
                "Read or set Android screen brightness or auto/manual mode.",
                brightProps, new JSONArray()
        ));

        JSONObject camProps = new JSONObject();
        camProps.put("facing", new JSONObject().put("type", "string").put("description", "back (default) or front"));
        camProps.put("output_path", new JSONObject().put("type", "string").put("description", "Optional .jpg output path"));
        camProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (3000..25000, default 12000)"));
        tools.put(BridgeJson.makeToolSchema(
                "android_camera_photo",
                "Capture an upright, auto-exposed still JPEG photo using Android Camera2.",
                camProps, new JSONArray()
        ));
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

    private static int resolveSensorType(String key) {
        switch (key) {
            case "accelerometer":
            case "accel": return Sensor.TYPE_ACCELEROMETER;
            case "gyroscope":
            case "gyro": return Sensor.TYPE_GYROSCOPE;
            case "light": return Sensor.TYPE_LIGHT;
            case "proximity": return Sensor.TYPE_PROXIMITY;
            case "magnetic":
            case "magnetic_field":
            case "magnetometer": return Sensor.TYPE_MAGNETIC_FIELD;
            case "pressure":
            case "barometer": return Sensor.TYPE_PRESSURE;
            case "gravity": return Sensor.TYPE_GRAVITY;
            case "rotation_vector":
            case "rotation": return Sensor.TYPE_ROTATION_VECTOR;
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

    private static Size pickSmallPreviewSize(Size[] sizes) {
        Size best = sizes[0];
        int bestArea = best.getWidth() * best.getHeight();
        for (Size s : sizes) {
            int area = s.getWidth() * s.getHeight();
            if (s.getWidth() >= 320 && s.getHeight() >= 240 && (area < bestArea || best.getWidth() < 320)) {
                best = s;
                bestArea = area;
            }
        }
        return best;
    }

    private File resolveWritableOutputFile(String requestedPath, String defaultFilename) {
        String p = requestedPath == null ? "" : requestedPath.trim();
        if (!p.isEmpty()) {
            File f = p.startsWith("/root/")
                    ? new File(LinuxEnv.getRootfsDir(ctx), p.substring(1))
                    : new File(p);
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
}
