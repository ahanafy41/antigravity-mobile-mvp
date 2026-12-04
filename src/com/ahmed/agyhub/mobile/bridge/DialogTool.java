package com.ahmed.agyhub.mobile.bridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.ahmed.agyhub.mobile.MainActivity;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class DialogTool {

    private final Context ctx;

    public DialogTool(Context ctx) {
        this.ctx = ctx.getApplicationContext();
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
        if (optArr != null) for (int i = 0; i < optArr.length(); i++) optionList.add(optArr.optString(i, ""));
        if ("choice".equals(type) && optionList.isEmpty()) return BridgeJson.err("نوع choice يتطلب مصفوفة options غير فارغة.");

        AtomicReference<JSONObject> resultRef = new AtomicReference<>(null);
        AtomicReference<AlertDialog> dialogRef = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);
        Handler main = new Handler(Looper.getMainLooper());
        main.post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) { latch.countDown(); return; }
            try {
                AlertDialog dlg = DialogUiBuilder.build(
                        activity, type, title, message, hint, defaultVal, optionList, resultRef, latch);
                dialogRef.set(dlg);
                dlg.show();
            } catch (Exception e) { latch.countDown(); }
        });

        boolean answered = false;
        try { answered = latch.await(timeoutMs, TimeUnit.MILLISECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        if (!answered) {
            main.post(() -> {
                AlertDialog dlg = dialogRef.get();
                if (dlg != null && dlg.isShowing()) try { dlg.dismiss(); } catch (Exception ignored) {}
            });
            return BridgeJson.ok().put("cancelled", true).put("timed_out", true);
        }
        JSONObject res = resultRef.get();
        return res != null ? res : BridgeJson.err("تعذر عرض مربع الحوار.");
    }
}
