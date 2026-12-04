package com.ahmed.agyhub.mobile.bridge;

import android.util.Size;

public final class CameraSizePicker {

    private CameraSizePicker() {
    }

    public static Size pickJpegSize(Size[] sizes, Size def) {
        if (sizes == null || sizes.length == 0) return def;
        Size best = sizes[0];
        for (Size s : sizes) {
            if (s.getWidth() <= 1920 && s.getHeight() <= 1080
                    && (best.getWidth() > 1920 || s.getWidth() * s.getHeight() > best.getWidth() * best.getHeight())) {
                best = s;
            }
        }
        return best;
    }

    public static Size pickPreviewSize(Size[] sizes, Size def) {
        if (sizes == null || sizes.length == 0) return def;
        Size best = sizes[0];
        int bestArea = best.getWidth() * best.getHeight();
        for (Size s : sizes) {
            int a = s.getWidth() * s.getHeight();
            if (s.getWidth() >= 320 && s.getHeight() >= 240 && (a < bestArea || best.getWidth() < 320)) {
                best = s;
                bestArea = a;
            }
        }
        return best;
    }
}
