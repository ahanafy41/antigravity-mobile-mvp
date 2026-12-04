package com.ahmed.agyhub.mobile.service;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;

import com.ahmed.agyhub.mobile.HubService;

public final class HubWakeLockHelper {

    private static final String PREFS_NAME = "agy_service_prefs";
    private static final String PREF_WAKELOCK = "wakelock_enabled";

    private PowerManager.WakeLock wakeLock;

    public static boolean isPreferred(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(PREF_WAKELOCK, true);
    }

    public static void setPreferred(Context ctx, boolean enabled) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        sp.edit().putBoolean(PREF_WAKELOCK, enabled).apply();
    }

    public void applyPreference(Context ctx) {
        if (isPreferred(ctx)) {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AntigravityMobile::HubWakeLock");
                    wakeLock.setReferenceCounted(false);
                }
            }
            if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire();
            HubService.wakeLockActive = wakeLock != null && wakeLock.isHeld();
        } else {
            release();
        }
    }

    public void release() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (RuntimeException ignored) {
            }
        }
        HubService.wakeLockActive = false;
    }
}
