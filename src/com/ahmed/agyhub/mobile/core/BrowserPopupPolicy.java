package com.ahmed.agyhub.mobile.core;

/**
 * Pure-JVM security policy for WebView popup windows (OAuth / GSI flows).
 * Zero android.* or org.json.* imports.
 */
public final class BrowserPopupPolicy {

    public static final int MAX_POPUP_DEPTH = 2;
    private static final String BLANK_URL = "about:blank";

    private BrowserPopupPolicy() {}

    public static boolean canOpenPopup(int currentDepth) {
        return currentDepth >= 0 && currentDepth < MAX_POPUP_DEPTH;
    }

    public static boolean isAllowedPopupUrl(String rawUrl) {
        if (rawUrl == null) return false;
        String trimmed = rawUrl.trim();
        if (trimmed.isEmpty() || BLANK_URL.equalsIgnoreCase(trimmed)) return true;
        return BrowserUrlPolicy.normalizeHttpUrl(trimmed) != null;
    }
}
