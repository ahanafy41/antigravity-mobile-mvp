package com.ahmed.agyhub.mobile.core;

/**
 * Pure Java formatter and throttler for first-run setup progress messages.
 * Turns noisy apt-get/download output into calm, screen-reader-friendly milestones.
 */
public final class SetupProgressFormatter {

    public static final class AptStage {
        public final String key;
        public final int percent;
        public final String message;

        public AptStage(String key, int percent, String message) {
            this.key = key;
            this.percent = percent;
            this.message = message;
        }
    }

    private SetupProgressFormatter() {}

    /**
     * Maps raw 0..100 download percentage into coarse 25% buckets (0, 25, 50, 75, 100)
     * so screen readers do not repeat progress every few seconds.
     */
    public static int downloadBucket(int rawPercent) {
        if (rawPercent < 0) return 0;
        if (rawPercent >= 100) return 100;
        return (rawPercent / 25) * 25;
    }

    /**
     * Scales download progress (0..100) into overall setup progress (5..35%).
     */
    public static int overallDownloadPercent(int downloadBucket) {
        int clamped = BridgePolicy.clampInt(downloadBucket, 0, 100);
        return 5 + Math.round((clamped * 30f) / 100f);
    }

    /**
     * Maps noisy apt-get / ssh-keygen stdout lines into at most 4 calm Arabic stages.
     * Returns null for technical package lines that should stay in background logs only.
     */
    public static AptStage mapAptLineToStage(String rawLine) {
        if (rawLine == null) return null;
        String line = rawLine.trim();
        if (line.isEmpty()) return null;

        if (line.startsWith("Hit:") || line.startsWith("Ign:")
                || line.startsWith("Reading package lists")) {
            return new AptStage("updating", 60,
                    "الخطوة 3 من 4: جاري تحديث قائمة الأدوات الأساسية...");
        }
        if (line.startsWith("Need to get") || line.startsWith("Get:")
                || line.startsWith("Fetched")) {
            return new AptStage("downloading", 70,
                    "الخطوة 3 من 4: جاري تحميل الأدوات الأساسية الخفيفة...");
        }
        if (line.startsWith("Unpacking ") || line.startsWith("Preparing to unpack")
                || line.startsWith("Setting up ")) {
            return new AptStage("installing", 82,
                    "الخطوة 3 من 4: جاري تثبيت وتجهيز الأدوات على جهازك...");
        }
        if (line.contains("Generating public/private") || line.contains("Your identification has been saved")) {
            return new AptStage("ssh", 93,
                    "الخطوة 3 من 4: جاري إنشاء مفتاح الأمان SSH...");
        }
        return null;
    }
}
