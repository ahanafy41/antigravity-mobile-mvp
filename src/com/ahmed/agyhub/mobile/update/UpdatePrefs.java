package com.ahmed.agyhub.mobile.update;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * SharedPreferences state for OTA updates.
 */
final class UpdatePrefs {

    private static final String PREFS_NAME = "agy_update_prefs";
    private static final String PREF_AUTO_CHECK = "auto_check_enabled";
    private static final String PREF_LAST_CHECK_MS = "last_check_ms";
    private static final long CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L;

    private UpdatePrefs() {}

    static boolean isAutoCheckEnabled(Context ctx) {
        return prefs(ctx).getBoolean(PREF_AUTO_CHECK, true);
    }

    static void setAutoCheckEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(PREF_AUTO_CHECK, enabled).apply();
    }

    static boolean isDueForAutoCheck(Context ctx) {
        long now = System.currentTimeMillis();
        long last = prefs(ctx).getLong(PREF_LAST_CHECK_MS, 0L);
        return now - last >= CHECK_INTERVAL_MS;
    }

    static void markCheckedNow(Context ctx) {
        prefs(ctx).edit().putLong(PREF_LAST_CHECK_MS, System.currentTimeMillis()).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
