package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class SettingsMenuScreen {

    public interface Nav {
        void openScreen(int screenIdx);
        void openPlugins();
    }

    public final View view;
    public final TextView summaryText;

    public SettingsMenuScreen(Activity activity, Nav nav) {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        col.addView(UiTheme.makeSectionHeading(activity, "أقسام الإعدادات"));

        summaryText = new TextView(activity);
        summaryText.setTextColor(UiTheme.MUTED);
        summaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        summaryText.setPadding(UiTheme.dp(activity, 4), UiTheme.dp(activity, 4),
                UiTheme.dp(activity, 4), UiTheme.dp(activity, 10));
        col.addView(summaryText);

        addCat(activity, col, "1. بيئة لينكس وحزمة المطورين (13 أداة)", () -> nav.openScreen(1));
        addCat(activity, col, "2. جسر أندرويد (23 أداة MCP + تشخيص ذاتي)", () -> nav.openScreen(2));
        addCat(activity, col, "3. الربط السحابي (Remote MCP و SSH / VPS)", () -> nav.openScreen(3));
        addCat(activity, col, "4. الصلاحيات والطاقة (WakeLock، الموقع، الكاميرا، الملفات)", () -> nav.openScreen(4));
        addCat(activity, col, "5. التحكم في الخادم والسجلات والتحديث (OTA)", () -> nav.openScreen(5));
        addCat(activity, col, "6. متجر إضافات أندرويد (17 إضافة ARM64)", nav::openPlugins);

        Button i18nBtn = UiTheme.makeMenuCategoryButton(activity, WebI18nInjector.statusLabel(activity));
        i18nBtn.setOnClickListener(v -> {
            boolean enabled = WebI18nInjector.toggle(activity);
            i18nBtn.setText(WebI18nInjector.statusLabel(activity));
            summaryText.setText(enabled
                    ? "تم تفعيل تعريب واجهة الويب (أعد تحميل صفحة أنتي جرافيتي لتطبيق التغيير)."
                    : "تم تعطيل تعريب واجهة الويب (أعد تحميل صفحة أنتي جرافيتي لتطبيق التغيير).");
        });
        col.addView(i18nBtn);

        scroll.addView(col);
        this.view = scroll;
    }

    private static void addCat(Activity a, LinearLayout col, String label, Runnable onClick) {
        Button b = UiTheme.makeMenuCategoryButton(a, label);
        b.setOnClickListener(v -> onClick.run());
        col.addView(b);
    }
}
