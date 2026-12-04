package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.content.SharedPreferences;

public final class BridgePrefs {

    public static final String PREFS_NAME = "agy_bridge_prefs";
    public static final String PREF_BATTERY = "allow_battery";
    public static final String PREF_NETWORK = "allow_network";
    public static final String PREF_CLIPBOARD = "allow_clipboard";
    public static final String PREF_NOTIFY = "allow_notify";
    public static final String PREF_INTENTS = "allow_intents";
    public static final String PREF_HARDWARE = "allow_hardware";
    public static final String PREF_WIFI = "allow_wifi";
    public static final String PREF_DIALOG = "allow_dialog";
    public static final String PREF_APPS = "allow_apps";

    private BridgePrefs() {
    }

    public static boolean isEnabled(Context ctx, String key) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(key, true);
    }

    public static void setEnabled(Context ctx, String key, boolean enabled) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        sp.edit().putBoolean(key, enabled).apply();
    }
}
