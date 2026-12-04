package com.ahmed.agyhub.mobile.bridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

public final class DialogUiBuilder {

    private DialogUiBuilder() {
    }

    public static AlertDialog build(Activity activity, String type, String title, String message,
                                    String hint, String defaultVal, List<String> optionList,
                                    AtomicReference<JSONObject> resultRef, CountDownLatch latch) {
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle(title);
        if (!message.isEmpty() && !"choice".equals(type)) b.setMessage(message);
        b.setCancelable(true);
        b.setOnCancelListener(d -> { setCancelled(resultRef); latch.countDown(); });

        if ("text".equals(type)) {
            configureTextDialog(activity, b, hint, defaultVal, resultRef, latch);
        } else if ("choice".equals(type)) {
            String[] items = optionList.toArray(new String[0]);
            b.setItems(items, (d, which) -> {
                try {
                    resultRef.compareAndSet(null, BridgeJson.ok().put("cancelled", false)
                            .put("index", which).put("choice", items[which]));
                } catch (JSONException ignored) {}
                latch.countDown();
            });
            b.setNegativeButton("إلغاء", (d, w) -> { setCancelled(resultRef); latch.countDown(); });
        } else {
            b.setPositiveButton("نعم", (d, w) -> { setConfirm(resultRef, true); latch.countDown(); });
            b.setNegativeButton("لا", (d, w) -> { setConfirm(resultRef, false); latch.countDown(); });
        }
        return b.create();
    }

    private static void configureTextDialog(Activity activity, AlertDialog.Builder b, String hint,
                                            String defaultVal, AtomicReference<JSONObject> resultRef,
                                            CountDownLatch latch) {
        EditText input = new EditText(activity);
        input.setHint(hint);
        input.setContentDescription(hint);
        if (!defaultVal.isEmpty()) input.setText(defaultVal);
        b.setView(input);
        b.setPositiveButton("موافق", (d, w) -> {
            try {
                resultRef.compareAndSet(null, BridgeJson.ok().put("cancelled", false)
                        .put("text", input.getText().toString()));
            } catch (JSONException ignored) {}
            latch.countDown();
        });
        b.setNegativeButton("إلغاء", (d, w) -> { setCancelled(resultRef); latch.countDown(); });
    }

    private static void setCancelled(AtomicReference<JSONObject> resultRef) {
        try { resultRef.compareAndSet(null, BridgeJson.ok().put("cancelled", true)); } catch (JSONException ignored) {}
    }

    private static void setConfirm(AtomicReference<JSONObject> resultRef, boolean confirmed) {
        try {
            resultRef.compareAndSet(null, BridgeJson.ok().put("cancelled", false).put("confirmed", confirmed));
        } catch (JSONException ignored) {}
    }
}
