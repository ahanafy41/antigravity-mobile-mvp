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
        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع إلى قائمة الإعدادات", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> onBack.run());
        col.addView(backBtn);
        col.addView(UiTheme.makeSectionHeading(activity, "بيئة لينكس والباقات الاختيارية"));

        outputText = UiTheme.makeOutputBox(activity, "نتيجة فحص الأدوات أو تثبيت الباقات ستظهر هنا.");

        Button checkBtn = UiTheme.makeFullWidthButton(activity, "فحص حالة الأدوات المثبتة + agy-android", UiTheme.PRIMARY);
        checkBtn.setOnClickListener(v -> {
            statusCb.onStatus("جاري فحص حالة الأدوات المثبتة...");
            new Thread(() -> {
                String report = LinuxEnv.checkCoreToolkit(activity);
                statusCb.onStatus("اكتمل فحص الأدوات.");
                activity.runOnUiThread(() -> outputText.setText(report));
            }, "agy-check-toolkit").start();
        });
        col.addView(checkBtn);

        col.addView(UiTheme.makeSectionHeading(activity, "الباقات الاختيارية (تُثبّت عند الحاجة)"));
        addPackBtn(activity, col, "تثبيت باقة الويب (Node.js و npm)", UiTheme.SUCCESS,
                () -> runner.runQuickTool("تثبيت باقة Node.js و npm", LinuxEnv.buildNodePackInstallCommand(), outputText));
        addPackBtn(activity, col, "تثبيت باقة الميديا و Python (pip و venv و FFmpeg و yt-dlp)", UiTheme.SUCCESS,
                () -> runner.runQuickTool("تثبيت باقة الميديا و Python", LinuxEnv.buildMediaPythonPackInstallCommand(), outputText));
        addPackBtn(activity, col, "تثبيت باقة المترجمات وقواعد البيانات (GCC/Make و SQLite3)", UiTheme.SUCCESS,
                () -> runner.runQuickTool("تثبيت باقة المترجمات وقواعد البيانات", LinuxEnv.buildBuildDbPackInstallCommand(), outputText));
        addPackBtn(activity, col, "تثبيت جميع الأدوات الـ 13 دفعة واحدة", UiTheme.BTN,
                () -> runner.runQuickTool("استكمال جميع الأدوات الـ 13",
                        LinuxEnv.buildFullToolkitInstallCommand() + " && echo 'اكتمل تثبيت جميع الأدوات الـ 13.'", outputText));

        col.addView(UiTheme.makeSectionHeading(activity, "صيانة بيئة Debian"));
        addPackBtn(activity, col, "تنظيف كاش apt و pip لتوفير المساحة", UiTheme.BTN,
                () -> runner.runQuickTool("تنظيف الكاش",
                        "apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip && echo 'تم تنظيف الكاش بنجاح.'", outputText));
        addPackBtn(activity, col, "إعادة التجهيز السريع لـ Debian من الصفر", UiTheme.BTN, runner::startManualReinstall);
        addPackBtn(activity, col, "حذف بيئة Debian (مع الحفاظ على حسابك ومفاتيح SSH)", UiTheme.DANGER, runner::startDeleteDebian);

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
