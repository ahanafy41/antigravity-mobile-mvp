package com.ahmed.agyhub.mobile.core;

/**
 * Pure Java security and validation policies (zero android.* dependencies).
 * Directly unit-tested on the JVM in CI before packaging the APK.
 */
public final class BridgePolicy {

    private BridgePolicy() {}

    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    public static boolean isLocalHost(String host) {
        return "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host);
    }

    public static boolean isAllowedHttpUrl(String target) {
        if (target == null) return false;
        String t = target.trim();
        return t.startsWith("http://") || t.startsWith("https://");
    }

    public static boolean isAllowedStorageFilePath(String target) {
        if (target == null) return false;
        String t = target.trim();
        if (t.contains("..") || t.indexOf('\0') >= 0) {
            return false;
        }
        return t.startsWith("/sdcard/")
                || t.startsWith("/storage/")
                || t.startsWith("/ext_sd/");
    }

    public static boolean isAllowedOpenTarget(String target) {
        return isAllowedHttpUrl(target) || isAllowedStorageFilePath(target);
    }

    public static boolean containsArabic(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) return true;
        }
        return false;
    }

    public static int clampInt(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    public static long clampLong(long val, long min, long max) {
        return Math.max(min, Math.min(max, val));
    }
}
