package com.ahmed.agyhub.mobile.bridge;

import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.media.ImageReader;
import android.os.Handler;

import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class Camera2SessionRunner {

    private Camera2SessionRunner() {
    }

    public static void openAndCapture(
            CameraManager cm, String camId, int jpegOrientation,
            ImageReader previewReader, ImageReader jpegReader, Handler camHandler,
            CountDownLatch doneLatch, AtomicReference<String> errorRef,
            AtomicReference<CameraDevice> devRef, AtomicReference<CameraCaptureSession> sessRef,
            AtomicInteger warmupFrames) throws android.hardware.camera2.CameraAccessException {
        AtomicBoolean stillTriggered = new AtomicBoolean(false);
        cm.openCamera(camId, new CameraDevice.StateCallback() {
            @Override public void onOpened(CameraDevice camera) {
                devRef.set(camera);
                try {
                    camera.createCaptureSession(
                            Arrays.asList(previewReader.getSurface(), jpegReader.getSurface()),
                            buildSessionCb(camera, jpegOrientation, previewReader, jpegReader,
                                    camHandler, doneLatch, errorRef, sessRef, warmupFrames, stillTriggered),
                            camHandler);
                } catch (Exception e) {
                    errorRef.set("فشل إنشاء جلسة الكاميرا: " + e.getMessage());
                    doneLatch.countDown();
                }
            }
            @Override public void onDisconnected(CameraDevice c) { errorRef.set("تم فصل الكاميرا."); doneLatch.countDown(); }
            @Override public void onError(CameraDevice c, int err) { errorRef.set("خطأ في الكاميرا (كود " + err + ")."); doneLatch.countDown(); }
        }, camHandler);
    }

    private static CameraCaptureSession.StateCallback buildSessionCb(
            CameraDevice camera, int jpegOrientation, ImageReader previewReader, ImageReader jpegReader,
            Handler camHandler, CountDownLatch doneLatch, AtomicReference<String> errorRef,
            AtomicReference<CameraCaptureSession> sessRef, AtomicInteger warmupFrames, AtomicBoolean stillTriggered) {
        return new CameraCaptureSession.StateCallback() {
            @Override public void onConfigured(CameraCaptureSession session) {
                sessRef.set(session);
                Runnable fireStill = () -> {
                    if (!stillTriggered.compareAndSet(false, true)) return;
                    try {
                        try { session.stopRepeating(); } catch (Exception ignored) {}
                        CaptureRequest.Builder still = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                        still.addTarget(jpegReader.getSurface());
                        still.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                        still.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                        still.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        still.set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation);
                        session.capture(still.build(), null, camHandler);
                    } catch (Exception e) { errorRef.set("فشل التقاط الصورة: " + e.getMessage()); doneLatch.countDown(); }
                };
                startPreviewWarmup(camera, session, previewReader, camHandler, warmupFrames, fireStill);
            }
            @Override public void onConfigureFailed(CameraCaptureSession s) {
                errorRef.set("فشل تهيئة جلسة الكاميرا."); doneLatch.countDown();
            }
        };
    }

    private static void startPreviewWarmup(CameraDevice camera, CameraCaptureSession session,
                                           ImageReader previewReader, Handler camHandler,
                                           AtomicInteger warmupFrames, Runnable fireStill) {
        try {
            CaptureRequest.Builder preview = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            preview.addTarget(previewReader.getSurface());
            preview.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
            preview.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            preview.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            session.setRepeatingRequest(preview.build(), new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest r, TotalCaptureResult res) {
                    int count = warmupFrames.incrementAndGet();
                    Integer ae = res.get(CaptureResult.CONTROL_AE_STATE);
                    boolean aeReady = ae == null || ae == CaptureResult.CONTROL_AE_STATE_CONVERGED
                            || ae == CaptureResult.CONTROL_AE_STATE_LOCKED
                            || ae == CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED;
                    if ((count >= 6 && aeReady) || count >= 18) fireStill.run();
                }
            }, camHandler);
            camHandler.postDelayed(fireStill, 900L);
        } catch (Exception e) { fireStill.run(); }
    }
}
