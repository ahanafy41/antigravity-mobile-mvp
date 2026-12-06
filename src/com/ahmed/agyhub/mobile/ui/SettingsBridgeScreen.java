package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.bridge.AndroidBridgeServer;

public final class SettingsBridgeScreen {

    public final View view;
    private final TextView outputText;
    private final Button batteryBtn, networkBtn, clipboardBtn, notifyBtn, intentsBtn;
    private final Button hardwareBtn, wifiBtn, dialogBtn, appsBtn;

    public SettingsBridgeScreen(Activity activity, Runnable onBack,
                                SettingsDialogs.StatusCallback statusCb, Runnable onRefresh) {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> onBack.run());
        col.addView(backBtn);
        col.addView(UiTheme.makeSectionHeading(activity, "جسر أندرويد"));

        batteryBtn = addCap(activity, col, "البطارية", AndroidBridgeServer.PREF_BATTERY, "البطارية", statusCb, onRefresh);
        networkBtn = addCap(activity, col, "الشبكة", AndroidBridgeServer.PREF_NETWORK, "الشبكة", statusCb, onRefresh);
        clipboardBtn = addCap(activity, col, "الحافظة", AndroidBridgeServer.PREF_CLIPBOARD, "الحافظة", statusCb, onRefresh);
        notifyBtn = addCap(activity, col, "الإشعارات", AndroidBridgeServer.PREF_NOTIFY, "الإشعارات", statusCb, onRefresh);
        intentsBtn = addCap(activity, col, "فتح الروابط والملفات", AndroidBridgeServer.PREF_INTENTS, "فتح الروابط والملفات", statusCb, onRefresh);
        hardwareBtn = addCap(activity, col, "الصوت والموقع والكاميرا", AndroidBridgeServer.PREF_HARDWARE, "الصوت والموقع والكاميرا", statusCb, onRefresh);
        wifiBtn = addCap(activity, col, "الواي فاي", AndroidBridgeServer.PREF_WIFI, "الواي فاي", statusCb, onRefresh);
        dialogBtn = addCap(activity, col, "مربعات الحوار", AndroidBridgeServer.PREF_DIALOG, "مربعات الحوار", statusCb, onRefresh);
        appsBtn = addCap(activity, col, "التطبيقات", AndroidBridgeServer.PREF_APPS, "التطبيقات", statusCb, onRefresh);

        outputText = UiTheme.makeOutputBox(activity, "لا توجد نتائج بعد.");
        Button diagBtn = UiTheme.makeFullWidthButton(activity,
                "فحص جسر أندرويد", UiTheme.SUCCESS);
        diagBtn.setOnClickListener(v -> {
            statusCb.onStatus("جارٍ فحص جسر أندرويد...");
            new Thread(() -> {
                String report = BridgeDiagnostics.runFullReport();
                statusCb.onStatus("اكتمل الفحص.");
                activity.runOnUiThread(() -> outputText.setText(report));
            }, "agy-self-diag").start();
        });
        col.addView(diagBtn);
        col.addView(outputText);
        scroll.addView(col);
        this.view = scroll;
    }

    private static Button addCap(Activity a, LinearLayout col, String title, String key, String arLabel,
                                 SettingsDialogs.StatusCallback cb, Runnable onRefresh) {
        Button b = UiTheme.makeFullWidthButton(a, title, UiTheme.BTN);
        b.setOnClickListener(v -> {
            boolean next = !AndroidBridgeServer.isCapabilityEnabled(a, key);
            AndroidBridgeServer.setCapabilityEnabled(a, key, next);
            cb.onStatus(arLabel + ": " + (next ? "مفعّل الآن" : "معطّل الآن"));
            onRefresh.run();
        });
        col.addView(b);
        return b;
    }

    public void refresh(Activity a) {
        batteryBtn.setText(lbl(a, "البطارية", AndroidBridgeServer.PREF_BATTERY));
        networkBtn.setText(lbl(a, "الشبكة", AndroidBridgeServer.PREF_NETWORK));
        clipboardBtn.setText(lbl(a, "الحافظة", AndroidBridgeServer.PREF_CLIPBOARD));
        notifyBtn.setText(lbl(a, "الإشعارات", AndroidBridgeServer.PREF_NOTIFY));
        intentsBtn.setText(lbl(a, "فتح الروابط والملفات", AndroidBridgeServer.PREF_INTENTS));
        hardwareBtn.setText(lbl(a, "الصوت والموقع والكاميرا", AndroidBridgeServer.PREF_HARDWARE));
        wifiBtn.setText(lbl(a, "الواي فاي", AndroidBridgeServer.PREF_WIFI));
        dialogBtn.setText(lbl(a, "مربعات الحوار", AndroidBridgeServer.PREF_DIALOG));
        appsBtn.setText(lbl(a, "التطبيقات", AndroidBridgeServer.PREF_APPS));
    }

    private static String lbl(Activity a, String name, String key) {
        return name + ": " + (AndroidBridgeServer.isCapabilityEnabled(a, key) ? "مفعّل" : "معطّل");
    }
}
