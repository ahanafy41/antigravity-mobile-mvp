package com.ahmed.agyhub.mobile.bridge;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.widget.EditText;

import com.ahmed.agyhub.mobile.MainActivity;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Phase 3 Android Bridge tools:
 *  - android_wifi_info
 *  - android_wifi_scan
 *  - android_dialog (confirm / text / choice, accessible AlertDialog)
 *  - android_apps_list
 *  - android_app_launch
 */
public final class AndroidPhase3Tools {

    private final Context ctx;

    public AndroidPhase3Tools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public JSONObject getWifiInfo() throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_WIFI)) {
            return BridgeJson.err("أدوات الواي فاي معطّلة من إعدادات جسر أندرويد.");
        }
        WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null) {
            return BridgeJson.err("WifiManager غير متاح على هذا الجهاز.");
        }
        boolean enabled = wm.isWifiEnabled();
        JSONObject out = BridgeJson.ok().put("wifi_enabled", enabled);
        if (!enabled) {
            return out;
        }
        try {
            //noinspection deprecation
            WifiInfo info = wm.getConnectionInfo();
            if (info != null) {
                String ssid = info.getSSID();
                if (ssid != null && ssid.startsWith("\"") && ssid.endsWith("\"") && ssid.length() >= 2) {
                    ssid = ssid.substring(1, ssid.length() - 1);
                }
                int ipInt = info.getIpAddress();
                String ipStr = String.format(Locale.US, "%d.%d.%d.%d",
                        (ipInt & 0xff), (ipInt >> 8 & 0xff), (ipInt >> 16 & 0xff), (ipInt >> 24 & 0xff));
                out.put("ssid", ssid != null ? ssid : "");
                out.put("bssid", info.getBSSID() != null ? info.getBSSID() : "");
                out.put("rssi_dbm", info.getRssi());
                out.put("link_speed_mbps", info.getLinkSpeed());
                out.put("frequency_mhz", info.getFrequency());
                out.put("ip_address", ipStr);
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
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return BridgeJson.permissionRequired(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null) {
            return BridgeJson.err("WifiManager غير متاح على هذا الجهاز.");
        }
        if (!wm.isWifiEnabled()) {
            return BridgeJson.err("الواي فاي مغلق حالياً على الموبايل.");
        }
        boolean scanTriggered = false;
        try {
            //noinspection deprecation
            scanTriggered = wm.startScan();
        } catch (Exception ignored) {
        }
        List<ScanResult> results;
        try {
            results = wm.getScanResults();
        } catch (SecurityException se) {
            return BridgeJson.permissionRequired(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        List<ScanResult> sorted = new ArrayList<>(results != null ? results : Collections.emptyList());
        Collections.sort(sorted, (a, b) -> Integer.compare(b.level, a.level));

        JSONArray arr = new JSONArray();
        for (ScanResult sr : sorted) {
            JSONObject net = new JSONObject();
            net.put("ssid", sr.SSID != null ? sr.SSID : "");
            net.put("bssid", sr.BSSID != null ? sr.BSSID : "");
            net.put("rssi_dbm", sr.level);
            net.put("frequency_mhz", sr.frequency);
            net.put("capabilities", sr.capabilities != null ? sr.capabilities : "");
            arr.put(net);
        }
        return BridgeJson.ok()
                .put("scan_triggered", scanTriggered)
                .put("count", arr.length())
                .put("networks", arr);
    }

    public JSONObject showDialog(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_DIALOG)) {
            return BridgeJson.err("مربعات الحوار التفاعلية معطّلة من إعدادات جسر أندرويد.");
        }
        Activity activity = MainActivity.getForegroundActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return BridgeJson.err("app_in_background").put("code", "app_in_background");
        }

        String type = args.optString("type", "confirm").trim().toLowerCase(Locale.US);
        String title = args.optString("title", "طلب من الوكيل الذكي");
        String message = args.optString("message", "");
        String hint = args.optString("hint", "اكتب إجابتك هنا");
        String defaultVal = args.optString("default_value", "");
        long timeoutMs = BridgePolicy.clampLong(args.optLong("timeout_ms", 60000L), 5000L, 180000L);

        List<String> optionList = new ArrayList<>();
        JSONArray optArr = args.optJSONArray("options");
        if (optArr != null) {
            for (int i = 0; i < optArr.length(); i++) {
                optionList.add(optArr.optString(i, ""));
            }
        }
        if ("choice".equals(type) && optionList.isEmpty()) {
            return BridgeJson.err("نوع choice يتطلب مصفوفة options غير فارغة.");
        }

        AtomicReference<JSONObject> resultRef = new AtomicReference<>(null);
        AtomicReference<AlertDialog> dialogRef = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);
        Handler main = new Handler(Looper.getMainLooper());

        main.post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) {
                latch.countDown();
                return;
            }
            AlertDialog.Builder b = new AlertDialog.Builder(activity);
            b.setTitle(title);
            if (!message.isEmpty() && !"choice".equals(type)) {
                b.setMessage(message);
            }
            b.setCancelable(true);
            b.setOnCancelListener(d -> {
                try {
                    resultRef.compareAndSet(null, BridgeJson.ok().put("cancelled", true));
                } catch (JSONException ignored) {
                }
                latch.countDown();
            });

            if ("text".equals(type)) {
                EditText input = new EditText(activity);
                input.setHint(hint);
                input.setContentDescription(hint);
                if (!defaultVal.isEmpty()) {
                    input.setText(defaultVal);
                }
                b.setView(input);
                b.setPositiveButton("موافق", (d, w) -> {
                    try {
                        resultRef.compareAndSet(null, BridgeJson.ok()
                                .put("cancelled", false)
                                .put("text", input.getText().toString()));
                    } catch (JSONException ignored) {
                    }
                    latch.countDown();
                });
                b.setNegativeButton("إلغاء", (d, w) -> {
                    try {
                        resultRef.compareAndSet(null, BridgeJson.ok().put("cancelled", true));
                    } catch (JSONException ignored) {
                    }
                    latch.countDown();
                });
            } else if ("choice".equals(type)) {
                String[] items = optionList.toArray(new String[0]);
                b.setItems(items, (d, which) -> {
                    try {
                        resultRef.compareAndSet(null, BridgeJson.ok()
                                .put("cancelled", false)
                                .put("index", which)
                                .put("choice", items[which]));
                    } catch (JSONException ignored) {
                    }
                    latch.countDown();
                });
                b.setNegativeButton("إلغاء", (d, w) -> {
                    try {
                        resultRef.compareAndSet(null, BridgeJson.ok().put("cancelled", true));
                    } catch (JSONException ignored) {
                    }
                    latch.countDown();
                });
            } else {
                b.setPositiveButton("نعم", (d, w) -> {
                    try {
                        resultRef.compareAndSet(null, BridgeJson.ok()
                                .put("cancelled", false)
                                .put("confirmed", true));
                    } catch (JSONException ignored) {
                    }
                    latch.countDown();
                });
                b.setNegativeButton("لا", (d, w) -> {
                    try {
                        resultRef.compareAndSet(null, BridgeJson.ok()
                                .put("cancelled", false)
                                .put("confirmed", false));
                    } catch (JSONException ignored) {
                    }
                    latch.countDown();
                });
            }

            try {
                AlertDialog dlg = b.create();
                dialogRef.set(dlg);
                dlg.show();
            } catch (Exception e) {
                latch.countDown();
            }
        });

        boolean answered = false;
        try {
            answered = latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        if (!answered) {
            main.post(() -> {
                AlertDialog dlg = dialogRef.get();
                if (dlg != null && dlg.isShowing()) {
                    try {
                        dlg.dismiss();
                    } catch (Exception ignored) {
                    }
                }
            });
            return BridgeJson.ok().put("cancelled", true).put("timed_out", true);
        }

        JSONObject res = resultRef.get();
        return res != null ? res : BridgeJson.err("تعذر عرض مربع الحوار.");
    }

    public JSONObject listApps(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_APPS)) {
            return BridgeJson.err("إدارة وتشغيل التطبيقات معطّلة من إعدادات جسر أندرويد.");
        }
        String query = args.optString("query", "").trim().toLowerCase(Locale.ROOT);
        int limit = BridgePolicy.clampInt(args.optInt("limit", 100), 1, 500);

        PackageManager pm = ctx.getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(mainIntent, 0);

        List<JSONObject> matched = new ArrayList<>();
        for (ResolveInfo ri : infos) {
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            CharSequence lblCs = ri.loadLabel(pm);
            String label = lblCs != null ? lblCs.toString() : pkg;
            if (!query.isEmpty()
                    && !label.toLowerCase(Locale.ROOT).contains(query)
                    && !pkg.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            JSONObject obj = new JSONObject();
            obj.put("label", label);
            obj.put("package_name", pkg);
            matched.add(obj);
        }

        Collections.sort(matched, Comparator.comparing(o -> o.optString("label", "").toLowerCase(Locale.ROOT)));
        JSONArray arr = new JSONArray();
        for (int i = 0; i < Math.min(limit, matched.size()); i++) {
            arr.put(matched.get(i));
        }
        return BridgeJson.ok()
                .put("count", arr.length())
                .put("total_matched", matched.size())
                .put("apps", arr);
    }

    public JSONObject launchApp(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_APPS)) {
            return BridgeJson.err("إدارة وتشغيل التطبيقات معطّلة من إعدادات جسر أندرويد.");
        }
        String pkg = args.optString("package_name", "").trim();
        if (pkg.isEmpty()) {
            return BridgeJson.err("يجب تمرير اسم الحزمة في الحقل package_name.");
        }
        PackageManager pm = ctx.getPackageManager();
        Intent launch = pm.getLaunchIntentForPackage(pkg);
        if (launch == null) {
            return BridgeJson.err("لم يتم العثور على تطبيق قابل للتشغيل بالحزمة: " + pkg);
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(launch);
        } catch (Exception e) {
            return BridgeJson.err("تعذر تشغيل التطبيق: " + e.getMessage());
        }
        return BridgeJson.ok().put("launched", pkg);
    }

    public void appendSchemas(JSONArray tools) throws JSONException {
        tools.put(BridgeJson.makeToolSchema(
                "android_wifi_info",
                "Read current Android Wi-Fi connection info (SSID, BSSID, RSSI, link speed, frequency, IP address).",
                new JSONObject(), new JSONArray()
        ));

        tools.put(BridgeJson.makeToolSchema(
                "android_wifi_scan",
                "Scan nearby Wi-Fi networks sorted by signal strength (requires ACCESS_FINE_LOCATION).",
                new JSONObject(), new JSONArray()
        ));

        JSONObject dlgProps = new JSONObject();
        dlgProps.put("type", new JSONObject().put("type", "string").put("description", "confirm (default), text, or choice"));
        dlgProps.put("title", new JSONObject().put("type", "string").put("description", "Dialog title"));
        dlgProps.put("message", new JSONObject().put("type", "string").put("description", "Dialog prompt message"));
        dlgProps.put("hint", new JSONObject().put("type", "string").put("description", "Input placeholder for type=text"));
        dlgProps.put("default_value", new JSONObject().put("type", "string").put("description", "Default input text for type=text"));
        dlgProps.put("options", new JSONObject().put("type", "array")
                .put("items", new JSONObject().put("type", "string"))
                .put("description", "List of choices for type=choice"));
        dlgProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (5000..180000, default 60000)"));
        tools.put(BridgeJson.makeToolSchema(
                "android_dialog",
                "Show an accessible native Android dialog (confirm/text/choice) while Nexus Shell is in the foreground.",
                dlgProps, new JSONArray()
        ));

        JSONObject appsProps = new JSONObject();
        appsProps.put("query", new JSONObject().put("type", "string").put("description", "Optional search filter by app name or package"));
        appsProps.put("limit", new JSONObject().put("type", "integer").put("description", "Max apps to return (1..500, default 100)"));
        tools.put(BridgeJson.makeToolSchema(
                "android_apps_list",
                "List installed launchable Android applications.",
                appsProps, new JSONArray()
        ));

        JSONObject launchProps = new JSONObject();
        launchProps.put("package_name", new JSONObject().put("type", "string").put("description", "Android package name to launch"));
        tools.put(BridgeJson.makeToolSchema(
                "android_app_launch",
                "Launch an installed Android app by package name.",
                launchProps, new JSONArray().put("package_name")
        ));
    }
}
