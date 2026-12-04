package com.ahmed.agyhub.mobile.update;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.ahmed.agyhub.mobile.core.AppUpdateChecker;
import com.ahmed.agyhub.mobile.ui.UiTheme;

final class UpdateDialogHelper {

    private UpdateDialogHelper() {
    }

    static void showTokenConfig(Activity activity, AppUpdateManager.StatusCallback cb) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setPadding(UiTheme.dp(activity, 16), UiTheme.dp(activity, 12), UiTheme.dp(activity, 16), UiTheme.dp(activity, 8));
        EditText tokenIn = new EditText(activity);
        tokenIn.setHint("الصق توكن GitHub (اختياري) أو اتركه فارغاً للمسح");
        tokenIn.setSingleLine(true);
        tokenIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(tokenIn);
        new AlertDialog.Builder(activity)
                .setTitle("توكن GitHub الاختياري").setView(layout)
                .setPositiveButton("حفظ", (d, w) -> {
                    String val = tokenIn.getText().toString().trim();
                    UpdatePrefs.saveToken(activity, val);
                    if (cb != null) cb.onStatus(val.isEmpty() ? "تم مسح التوكن." : "تم حفظ التوكن.");
                }).setNegativeButton("إلغاء", null).show();
    }

    static void showUpdatePrompt(Activity act, AppUpdateChecker.ReleaseInfo info, String cur, Runnable onInstall) {
        if (act.isFinishing() || act.isDestroyed()) return;
        long mb = info.apkSizeBytes > 0 ? Math.max(1L, info.apkSizeBytes / (1024 * 1024)) : 65L;
        String msg = "الإصدار الحالي: v" + cur + "\nالإصدار الجديد: v" + info.version + " (~" + mb + " ميجابايت)\n\n"
                + (info.releaseNotes.isEmpty() ? "يتضمن تحديثات وتحسينات جديدة." : info.releaseNotes);
        new AlertDialog.Builder(act).setTitle("تحديث جديد متاح: Antigravity v" + info.version).setMessage(msg)
                .setPositiveButton("تحديث وتثبيت الآن", (d, w) -> onInstall.run())
                .setNegativeButton("لاحقاً", null).show();
    }
}
