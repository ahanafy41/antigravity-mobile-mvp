package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;

import com.ahmed.agyhub.mobile.HubService;

import org.json.JSONException;
import org.json.JSONObject;

public final class BatteryNetworkTools {

    private final Context ctx;

    public BatteryNetworkTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject getBatteryStatus() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_BATTERY)) {
            return BridgeJson.err("قراءة حالة البطارية معطّلة من إعدادات جسر أندرويد.");
        }
        Intent battery = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        JSONObject out = BridgeJson.ok();
        if (battery != null) {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int pct = scale > 0 ? Math.round((level * 100f) / scale) : level;
            int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            int tempTenths = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);

            out.put("percentage", pct);
            out.put("status", mapBatteryStatus(status));
            out.put("plugged", mapPlugged(plugged));
            out.put("temperature_c", tempTenths / 10.0);
        }
        out.put("wakelock_active", HubService.wakeLockActive);
        return out;
    }

    private static String mapBatteryStatus(int status) {
        if (status == BatteryManager.BATTERY_STATUS_CHARGING) return "charging";
        if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) return "discharging";
        if (status == BatteryManager.BATTERY_STATUS_FULL) return "full";
        if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING) return "not_charging";
        return "unknown";
    }

    private static String mapPlugged(int plugged) {
        if (plugged == BatteryManager.BATTERY_PLUGGED_AC) return "ac";
        if (plugged == BatteryManager.BATTERY_PLUGGED_USB) return "usb";
        if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) return "wireless";
        return "unplugged";
    }

    public JSONObject getNetworkStatus() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_NETWORK)) {
            return BridgeJson.err("قراءة حالة الشبكة معطّلة من إعدادات جسر أندرويد.");
        }
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return BridgeJson.err("ConnectivityManager unavailable");
        Network active = cm.getActiveNetwork();
        NetworkCapabilities caps = active != null ? cm.getNetworkCapabilities(active) : null;
        if (caps == null) return BridgeJson.ok().put("connected", false).put("type", "none");

        boolean wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        boolean cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
        return BridgeJson.ok()
                .put("connected", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
                .put("validated", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                .put("type", wifi ? "wifi" : (cellular ? "cellular" : "other"))
                .put("vpn", caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
                .put("metered", cm.isActiveNetworkMetered());
    }
}
