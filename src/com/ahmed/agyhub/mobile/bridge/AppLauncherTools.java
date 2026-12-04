package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class AppLauncherTools {

    private final Context ctx;

    public AppLauncherTools(Context ctx) {
        this.ctx = ctx.getApplicationContext();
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

        List<JSONObject> matched = new ArrayList<>();
        for (ResolveInfo ri : pm.queryIntentActivities(mainIntent, 0)) {
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            CharSequence lblCs = ri.loadLabel(pm);
            String label = lblCs != null ? lblCs.toString() : pkg;
            if (!query.isEmpty() && !label.toLowerCase(Locale.ROOT).contains(query)
                    && !pkg.toLowerCase(Locale.ROOT).contains(query)) continue;
            matched.add(new JSONObject().put("label", label).put("package_name", pkg));
        }
        Collections.sort(matched, Comparator.comparing(o -> o.optString("label", "").toLowerCase(Locale.ROOT)));
        JSONArray arr = new JSONArray();
        for (int i = 0; i < Math.min(limit, matched.size()); i++) arr.put(matched.get(i));
        return BridgeJson.ok().put("count", arr.length()).put("total_matched", matched.size()).put("apps", arr);
    }

    public JSONObject launchApp(JSONObject args) throws JSONException {
        if (!AndroidBridgeServer.isCapabilityEnabled(ctx, AndroidBridgeServer.PREF_APPS)) {
            return BridgeJson.err("إدارة وتشغيل التطبيقات معطّلة من إعدادات جسر أندرويد.");
        }
        String pkg = args.optString("package_name", "").trim();
        if (pkg.isEmpty()) return BridgeJson.err("يجب تمرير اسم الحزمة في الحقل package_name.");
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) return BridgeJson.err("لم يتم العثور على تطبيق قابل للتشغيل بالحزمة: " + pkg);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(launch); }
        catch (Exception e) { return BridgeJson.err("تعذر تشغيل التطبيق: " + e.getMessage()); }
        return BridgeJson.ok().put("launched", pkg);
    }
}
