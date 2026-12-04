package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.LinuxEnv;

public final class SettingsRemoteScreen {

    public final View view;
    private final TextView outputText;

    public SettingsRemoteScreen(Activity activity, Runnable onBack,
                                SettingsDialogs.StatusCallback statusCb, Runnable onRestartHub) {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع إلى قائمة الإعدادات", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> onBack.run());
        col.addView(backBtn);
        col.addView(UiTheme.makeSectionHeading(activity, "الربط السحابي (Remote MCP و SSH / VPS)"));

        outputText = UiTheme.makeOutputBox(activity, "مفتاح SSH واختصارات VPS ستظهر هنا.");

        Button addMcp = UiTheme.makeFullWidthButton(activity, "إضافة سيرفر Remote MCP (HTTP)", UiTheme.PRIMARY);
        addMcp.setOnClickListener(v -> SettingsDialogs.showAddRemoteMcpDialog(activity, statusCb, onRestartHub));
        col.addView(addMcp);

        Button listMcp = UiTheme.makeFullWidthButton(activity, "عرض وحذف سيرفرات MCP المسجلة", UiTheme.BTN);
        listMcp.setOnClickListener(v -> SettingsDialogs.showManageMcpDialog(activity, statusCb));
        col.addView(listMcp);

        Button copySsh = UiTheme.makeFullWidthButton(activity, "نسخ مفتاح SSH العام (ed25519) للـ VPS و GitHub", UiTheme.SUCCESS);
        copySsh.setOnClickListener(v -> copyOrGenSsh(activity, statusCb));
        col.addView(copySsh);

        Button addVps = UiTheme.makeFullWidthButton(activity, "إضافة اختصار سيرفر VPS إلى ~/.ssh/config", UiTheme.BTN);
        addVps.setOnClickListener(v -> SettingsDialogs.showAddVpsDialog(activity, statusCb, outputText::setText));
        col.addView(addVps);

        Button viewVps = UiTheme.makeFullWidthButton(activity, "عرض اختصارات VPS المحفوظة", UiTheme.BTN);
        viewVps.setOnClickListener(v -> {
            outputText.setText(LinuxEnv.readSshConfig(activity));
            statusCb.onStatus("تم عرض اختصارات SSH/VPS.");
        });
        col.addView(viewVps);

        col.addView(outputText);
        scroll.addView(col);
        this.view = scroll;
    }

    private void copyOrGenSsh(Activity activity, SettingsDialogs.StatusCallback statusCb) {
        String pub = LinuxEnv.readPublicSshKey(activity);
        if (pub != null && !pub.isEmpty()) {
            UiTheme.copyToClipboard(activity, "مفتاح SSH العام", pub);
            outputText.setText("المفتاح العام (id_ed25519.pub):\n" + pub);
            statusCb.onStatus("تم نسخ مفتاح SSH العام إلى الحافظة.");
            return;
        }
        statusCb.onStatus("جاري توليد مفتاح SSH جديد (ed25519)...");
        new Thread(() -> {
            String msg = LinuxEnv.generateSshKeyIfMissing(activity);
            String gen = LinuxEnv.readPublicSshKey(activity);
            activity.runOnUiThread(() -> {
                if (gen != null && !gen.isEmpty()) {
                    UiTheme.copyToClipboard(activity, "مفتاح SSH العام", gen);
                    outputText.setText("المفتاح العام (id_ed25519.pub):\n" + gen);
                    statusCb.onStatus("تم توليد ونسخ مفتاح SSH العام إلى الحافظة.");
                } else {
                    outputText.setText(msg);
                    statusCb.onStatus(msg);
                }
            });
        }, "agy-ssh-gen").start();
    }
}
