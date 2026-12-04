package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.ahmed.agyhub.mobile.LinuxEnv;

import java.io.IOException;

public final class VpsDialog {

    private VpsDialog() {
    }

    public static void showAdd(Activity activity, SettingsDialogs.StatusCallback statusCb,
                               SettingsDialogs.OutputCallback outCb) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiTheme.dp(activity, 16), UiTheme.dp(activity, 12),
                UiTheme.dp(activity, 16), UiTheme.dp(activity, 8));

        EditText aliasIn = new EditText(activity);
        aliasIn.setHint("الاسم المختصر (مثلاً: myvps)"); aliasIn.setSingleLine(true);
        EditText hostIn = new EditText(activity);
        hostIn.setHint("عنوان السيرفر أو IP"); hostIn.setSingleLine(true);
        EditText userIn = new EditText(activity);
        userIn.setHint("اسم المستخدم (مثلاً: root)"); userIn.setSingleLine(true);
        EditText portIn = new EditText(activity);
        portIn.setHint("المنفذ (الافتراضي: 22)"); portIn.setText("22"); portIn.setSingleLine(true);
        portIn.setInputType(InputType.TYPE_CLASS_NUMBER);

        layout.addView(aliasIn); layout.addView(hostIn); layout.addView(userIn); layout.addView(portIn);
        new AlertDialog.Builder(activity).setTitle("إضافة اختصار سيرفر VPS").setView(layout)
                .setPositiveButton("حفظ", (d, w) -> {
                    String alias = aliasIn.getText().toString().trim();
                    String host = hostIn.getText().toString().trim();
                    String user = userIn.getText().toString().trim();
                    int port = 22;
                    try { port = Integer.parseInt(portIn.getText().toString().trim()); } catch (NumberFormatException ignored) {}
                    if (alias.isEmpty() || host.isEmpty() || user.isEmpty()) {
                        statusCb.onStatus("يرجى إدخال الاسم المختصر وعنوان السيرفر واسم المستخدم."); return;
                    }
                    try {
                        LinuxEnv.addVpsHostConfig(activity, alias, host, user, port);
                        statusCb.onStatus("تم حفظ اختصار VPS باسم " + alias + ". للاتصال اكتب: ssh " + alias);
                        outCb.onOutput(LinuxEnv.readSshConfig(activity));
                    } catch (IOException e) { statusCb.onStatus("فشل حفظ الإعداد: " + e.getMessage()); }
                })
                .setNegativeButton("إلغاء", null).show();
    }
}
