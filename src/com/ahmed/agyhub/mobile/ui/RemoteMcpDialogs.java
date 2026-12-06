package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.ahmed.agyhub.mobile.McpConfigManager;

import java.util.List;

public final class RemoteMcpDialogs {

    private RemoteMcpDialogs() {
    }

    public static void showAdd(Activity activity, SettingsDialogs.StatusCallback statusCb, Runnable onRestartHub) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiTheme.dp(activity, 16), UiTheme.dp(activity, 12),
                UiTheme.dp(activity, 16), UiTheme.dp(activity, 8));

        EditText nameIn = new EditText(activity);
        nameIn.setHint("اسم الخادم (مثلاً: vps-tools)");
        nameIn.setSingleLine(true);

        EditText urlIn = new EditText(activity);
        urlIn.setHint("الرابط (مثلاً: https://example.com/mcp)");
        urlIn.setSingleLine(true);
        urlIn.setInputType(InputType.TYPE_TEXT_VARIATION_URI);

        EditText headerIn = new EditText(activity);
        headerIn.setHint("الترويسة أو التوكن اختياري (Bearer TOKEN)");
        headerIn.setSingleLine(true);

        layout.addView(nameIn);
        layout.addView(urlIn);
        layout.addView(headerIn);

        new AlertDialog.Builder(activity)
                .setTitle("إضافة خادم MCP")
                .setView(layout)
                .setPositiveButton("حفظ", (d, w) -> {
                    try {
                        McpConfigManager.addRemoteHttpServer(activity, nameIn.getText().toString(),
                                urlIn.getText().toString(), headerIn.getText().toString());
                        statusCb.onStatus("تم حفظ الخادم. جارٍ إعادة التشغيل...");
                        onRestartHub.run();
                    } catch (Exception e) {
                        statusCb.onStatus("فشل الحفظ: " + e.getMessage());
                    }
                })
                .setNegativeButton("إلغاء", null).show();
    }

    public static void showManage(Activity activity, SettingsDialogs.StatusCallback statusCb) {
        List<McpConfigManager.McpEntry> entries = McpConfigManager.listServers(activity);
        if (entries.isEmpty()) { statusCb.onStatus("لا توجد خوادم MCP مسجلة."); return; }
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) labels[i] = entries.get(i).name + " -> " + entries.get(i).serverUrl;
        new AlertDialog.Builder(activity)
                .setTitle("خوادم MCP المسجلة")
                .setItems(labels, (d, which) -> {
                    McpConfigManager.McpEntry chosen = entries.get(which);
                    if (McpConfigManager.BRIDGE_SERVER_NAME.equals(chosen.name)) {
                        statusCb.onStatus("خادم android-bridge أساسي ويمكن ضبطه من قسم جسر أندرويد.");
                        return;
                    }
                    McpConfigManager.removeServer(activity, chosen.name);
                    statusCb.onStatus("تم حذف الخادم: " + chosen.name + ". أعد تشغيل الخادم.");
                })
                .setNegativeButton("إغلاق", null).show();
    }
}
