package com.ahmed.agyhub.mobile.bridge;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class WifiTools {

    private final Context ctx;

    public WifiTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject getWifiInfo() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_WIFI)) {
            return BridgeJson.err("أدوات الواي فاي معطّلة من إعدادات جسر أندرويد.");
        }
        WifiManager wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
        if (wm == null) return BridgeJson.err("WifiManager غير متاح على هذا الجهاز.");
        boolean enabled = wm.isWifiEnabled();
        JSONObject out = BridgeJson.ok().put("wifi_enabled", enabled);
        if (!enabled) return out;
        try {
            @SuppressWarnings("deprecation") WifiInfo info = wm.getConnectionInfo();
            if (info != null) {
                String ssid = info.getSSID();
                if (ssid != null && ssid.startsWith("\"") && ssid.endsWith("\"") && ssid.length() >= 2) {
                    ssid = ssid.substring(1, ssid.length() - 1);
                }
                int ipInt = info.getIpAddress();
                String ipStr = String.format(Locale.US, "%d.%d.%d.%d",
                        (ipInt & 0xff), (ipInt >> 8 & 0xff), (ipInt >> 16 & 0xff), (ipInt >> 24 & 0xff));
                out.put("ssid", ssid != null ? ssid : "")
                        .put("bssid", info.getBSSID() != null ? info.getBSSID() : "")
                        .put("rssi_dbm", info.getRssi())
                        .put("link_speed_mbps", info.getLinkSpeed())
                        .put("frequency_mhz", info.getFrequency())
                        .put("ip_address", ipStr);
                if ("<unknown ssid>".equals(ssid)) {
                    out.put("note", "أندرويد يخفي اسم الشبكة (SSID) إذا كان إذن الموقع أو GPS غير مفعّل.");
                }
            }
        } catch (SecurityException se) {
            return BridgeJson.permissionRequired(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        return out;
    }

    public JSONObject scanWifi() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_WIFI)) {
            return BridgeJson.err("أدوات الواي فاي معطّلة من إعدادات جسر أندرويد.");
        }
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return BridgeJson.permissionRequired(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        WifiManager wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
        if (wm == null) return BridgeJson.err("WifiManager غير متاح على هذا الجهاز.");
        if (!wm.isWifiEnabled()) return BridgeJson.err("الواي فاي مغلق حالياً على الموبايل.");

        boolean scanTriggered = false;
        try { @SuppressWarnings("deprecation") boolean s = wm.startScan(); scanTriggered = s; } catch (Exception ignored) {}
        List<ScanResult> results;
        try { results = wm.getScanResults(); }
        catch (SecurityException se) { return BridgeJson.permissionRequired(Manifest.permission.ACCESS_FINE_LOCATION); }

        List<ScanResult> sorted = new ArrayList<>(results != null ? results : Collections.emptyList());
        Collections.sort(sorted, (a, b) -> Integer.compare(b.level, a.level));
        JSONArray arr = new JSONArray();
        for (ScanResult sr : sorted) {
            arr.put(new JSONObject().put("ssid", sr.SSID != null ? sr.SSID : "")
                    .put("bssid", sr.BSSID != null ? sr.BSSID : "")
                    .put("rssi_dbm", sr.level).put("frequency_mhz", sr.frequency)
                    .put("capabilities", sr.capabilities != null ? sr.capabilities : ""));
        }
        return BridgeJson.ok().put("scan_triggered", scanTriggered).put("count", arr.length()).put("networks", arr);
    }
}
