package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.LinuxEnv;

public final class SettingsLinuxScreen {

    public final View view;
    public final TextView outputText;

    public SettingsLinuxScreen(Activity activity, Runnable onBack, SettingsActionRunner runner,
                               SettingsDialogs.StatusCallback statusCb) {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> onBack.run());
        col.addView(backBtn);
        col.addView(UiTheme.makeSectionHeading(activity, "بيئة لينكس والأدوات"));

        outputText = UiTheme.makeOutputBox(activity, "لا توجد نتائج بعد.");

        Button checkBtn = UiTheme.makeFullWidthButton(activity, "فحص الأدوات المثبتة", UiTheme.PRIMARY);
        checkBtn.setOnClickListener(v -> {
            statusCb.onStatus("جارٍ فحص الأدوات...");
            new Thread(() -> {
                String report = LinuxEnv.checkCoreToolkit(activity);
                statusCb.onStatus("اكتمل الفحص.");
                activity.runOnUiThread(() -> outputText.setText(report));
            }, "agy-check-toolkit").start();
        });
        col.addView(checkBtn);

        col.addView(UiTheme.makeSectionHeading(activity, "الباقات الاختيارية"));
        addPackBtn(activity, col, "تثبيت Node.js و npm", UiTheme.SUCCESS,
                () -> runner.runQuickTool("تثبيت Node.js و npm", LinuxEnv.buildNodePackInstallCommand(), outputText));
        addPackBtn(activity, col, "تثبيت أدوات الميديا و Python", UiTheme.SUCCESS,
                () -> runner.runQuickTool("تثبيت أدوات الميديا و Python", LinuxEnv.buildMediaPythonPackInstallCommand(), outputText));
        addPackBtn(activity, col, "تثبيت المترجمات و SQLite", UiTheme.SUCCESS,
                () -> runner.runQuickTool("تثبيت المترجمات و SQLite", LinuxEnv.buildBuildDbPackInstallCommand(), outputText));
        addPackBtn(activity, col, "تثبيت جميع الأدوات", UiTheme.BTN,
                () -> runner.runQuickTool("تثبيت جميع الأدوات",
                        LinuxEnv.buildFullToolkitInstallCommand() + " && echo 'اكتمل تثبيت جميع الأدوات.'", outputText));

        col.addView(UiTheme.makeSectionHeading(activity, "صيانة Debian"));
        addPackBtn(activity, col, "تنظيف الملفات المؤقتة", UiTheme.BTN,
                () -> runner.runQuickTool("تنظيف الملفات المؤقتة",
                        "apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip && echo 'تم التنظيف بنجاح.'", outputText));
        addPackBtn(activity, col, "إعادة تثبيت Debian", UiTheme.BTN, runner::startManualReinstall);
        addPackBtn(activity, col, "حذف Debian", UiTheme.DANGER, runner::startDeleteDebian);

        col.addView(outputText);
        scroll.addView(col);
        this.view = scroll;
    }

    private static void addPackBtn(Activity a, LinearLayout col, String label, int color, Runnable onClick) {
        Button b = UiTheme.makeFullWidthButton(a, label, color);
        b.setOnClickListener(v -> onClick.run());
        col.addView(b);
    }
}
