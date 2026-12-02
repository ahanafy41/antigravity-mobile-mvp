package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.McpConfigManager;

import java.io.IOException;
import java.util.List;

/**
 * Accessible AlertDialogs used by SettingsController and First-Run welcome flow.
 */
public final class SettingsDialogs {

    public interface StatusCallback {
        void onStatus(String message);
    }

    public interface OutputCallback {
        void onOutput(String text);
    }

    private SettingsDialogs() {}

    public static void showFirstRunWelcomeDialog(Activity activity, Runnable onStartInstall, Runnable onSkip) {
        String details = "أهلاً بك في Nexus Shell — بيئة تطوير وذكاء اصطناعي متكاملة على أندرويد بدون روت ومتوافقة بالكامل مع قارئات الشاشة.\n\n"
                + "ماذا سيحدث الآن في التشغيل الأول؟\n"
                + "- تحميل بيئة Debian ARM64 الكاملة (~34 ميجابايت).\n"
                + "- تثبيت حزمة المطورين (13 أداة): Node.js، npm، Python 3، pip، Git، tmux، OpenSSH، SQLite3، jq، unzip، FFmpeg، أدوات البناء GCC/Make، و yt-dlp.\n"
                + "- توليد مفتاح SSH (ed25519) وتجهيز مساحة العمل الداخلية /root/workspace.\n"
                + "- تفعيل جسر أندرويد الرسمي (23 أداة MCP): البطارية، الشبكة، الواي فاي، الفلاش، الاهتزاز، GPS، النطق الصوتي، الحساسات، الميكروفون، السطوع، الكاميرا، مربعات الحوار، والتطبيقات.\n\n"
                + "المساحة المطلوبة بعد الفك: حوالي 450 ميجابايت، ويستغرق التجهيز من 2 إلى 4 دقائق حسب سرعة الإنترنت.";

        new AlertDialog.Builder(activity)
                .setTitle("مرحباً بك في Nexus Shell")
                .setMessage(details)
                .setCancelable(false)
                .setPositiveButton("ابدأ التثبيت الآن", (d, w) -> onStartInstall.run())
                .setNegativeButton("تخطي مؤقتاً (الوضع الأساسي)", (d, w) -> onSkip.run())
                .show();
    }

    public static void showAddRemoteMcpDialog(Activity activity, StatusCallback statusCb, Runnable onRestartHub) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiTheme.dp(activity, 16), UiTheme.dp(activity, 12),
                UiTheme.dp(activity, 16), UiTheme.dp(activity, 8));

        EditText nameIn = new EditText(activity);
        nameIn.setHint("اسم السيرفر (مثلاً: vps-tools)");
        nameIn.setSingleLine(true);

        EditText urlIn = new EditText(activity);
        urlIn.setHint("الرابط (مثلاً: https://example.com/mcp)");
        urlIn.setSingleLine(true);
        urlIn.setInputType(InputType.TYPE_TEXT_VARIATION_URI);

        EditText headerIn = new EditText(activity);
        headerIn.setHint("الترويسة أو التوكن اختياري (مثلاً: Bearer TOKEN)");
        headerIn.setSingleLine(true);

        layout.addView(nameIn);
        layout.addView(urlIn);
        layout.addView(headerIn);

        new AlertDialog.Builder(activity)
                .setTitle("إضافة Remote MCP Server")
                .setView(layout)
                .setPositiveButton("حفظ وتفعيل", (d, w) -> {
                    try {
                        McpConfigManager.addRemoteHttpServer(
                                activity,
                                nameIn.getText().toString(),
                                urlIn.getText().toString(),
                                headerIn.getText().toString()
                        );
                        statusCb.onStatus("تم حفظ سيرفر Remote MCP. جاري إعادة تشغيل الخادم لتفعيله...");
                        onRestartHub.run();
                    } catch (Exception e) {
                        statusCb.onStatus("فشل الحفظ: " + e.getMessage());
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    public static void showManageMcpDialog(Activity activity, StatusCallback statusCb) {
        List<McpConfigManager.McpEntry> entries = McpConfigManager.listServers(activity);
        if (entries.isEmpty()) {
            statusCb.onStatus("لا توجد سيرفرات MCP مسجلة حالياً.");
            return;
        }
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            McpConfigManager.McpEntry e = entries.get(i);
            labels[i] = e.name + " -> " + e.serverUrl;
        }
        new AlertDialog.Builder(activity)
                .setTitle("سيرفرات MCP المسجلة (اضغط على أي سيرفر خارجي لحذفه)")
                .setItems(labels, (d, which) -> {
                    McpConfigManager.McpEntry chosen = entries.get(which);
                    if (McpConfigManager.BRIDGE_SERVER_NAME.equals(chosen.name)) {
                        statusCb.onStatus("سيرفر android-bridge أساسي؛ يمكنك التحكم بصلاحياته من قسم جسر أندرويد.");
                        return;
                    }
                    McpConfigManager.removeServer(activity, chosen.name);
                    statusCb.onStatus("تم حذف سيرفر MCP: " + chosen.name + ". أعد تشغيل الخادم للتطبيق.");
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    public static void showAddVpsDialog(Activity activity, StatusCallback statusCb, OutputCallback outCb) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiTheme.dp(activity, 16), UiTheme.dp(activity, 12),
                UiTheme.dp(activity, 16), UiTheme.dp(activity, 8));

        EditText aliasIn = new EditText(activity);
        aliasIn.setHint("الاسم المختصر (مثلاً: myvps)");
        aliasIn.setSingleLine(true);

        EditText hostIn = new EditText(activity);
        hostIn.setHint("عنوان السيرفر أو IP");
        hostIn.setSingleLine(true);

        EditText userIn = new EditText(activity);
        userIn.setHint("اسم المستخدم (مثلاً: root)");
        userIn.setSingleLine(true);

        EditText portIn = new EditText(activity);
        portIn.setHint("المنفذ (الافتراضي: 22)");
        portIn.setText("22");
        portIn.setSingleLine(true);
        portIn.setInputType(InputType.TYPE_CLASS_NUMBER);

        layout.addView(aliasIn);
        layout.addView(hostIn);
        layout.addView(userIn);
        layout.addView(portIn);

        new AlertDialog.Builder(activity)
                .setTitle("إضافة اختصار سيرفر VPS")
                .setView(layout)
                .setPositiveButton("حفظ", (d, w) -> {
                    String alias = aliasIn.getText().toString().trim();
                    String host = hostIn.getText().toString().trim();
                    String user = userIn.getText().toString().trim();
                    int port = 22;
                    try {
                        port = Integer.parseInt(portIn.getText().toString().trim());
                    } catch (NumberFormatException ignored) {
                    }
                    if (alias.isEmpty() || host.isEmpty() || user.isEmpty()) {
                        statusCb.onStatus("يرجى إدخال الاسم المختصر وعنوان السيرفر واسم المستخدم.");
                        return;
                    }
                    try {
                        LinuxEnv.addVpsHostConfig(activity, alias, host, user, port);
                        statusCb.onStatus("تم حفظ اختصار VPS باسم " + alias + ". للاتصال من التيرمينال اكتب: ssh " + alias);
                        outCb.onOutput(LinuxEnv.readSshConfig(activity));
                    } catch (IOException e) {
                        statusCb.onStatus("فشل حفظ الإعداد: " + e.getMessage());
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }
}
