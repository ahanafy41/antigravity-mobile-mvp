package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

public final class MainTabBar {

    public interface OnSelect {
        void onTabSelected(int index);
    }

    public final View view;
    private final Button hubBtn, browserBtn, termBtn, filesBtn, settingsBtn;

    public MainTabBar(Activity a, OnSelect onSelect, Runnable onSettingsReset) {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(UiTheme.SURFACE);
        bar.setPadding(UiTheme.dp(a, 4), UiTheme.dp(a, 6), UiTheme.dp(a, 4), UiTheme.dp(a, 6));

        hubBtn = UiTheme.makeTabButton(a, "أنتي جرافيتي", "تبويب واجهة أنتي جرافيتي الرئيسية");
        browserBtn = UiTheme.makeTabButton(a, "المتصفح", "تبويب المتصفح الداخلي المدمج بدون كروم");
        termBtn = UiTheme.makeTabButton(a, "التيرمينال", "تبويب تيرمينال لينكس وجلسات tmux");
        filesBtn = UiTheme.makeTabButton(a, "الملفات", "تبويب مدير الملفات المدمج للبيئة والجهاز والكارت");
        settingsBtn = UiTheme.makeTabButton(a, "الإعدادات", "تبويب أقسام الإعدادات المنظمة");

        hubBtn.setOnClickListener(v -> onSelect.onTabSelected(0));
        browserBtn.setOnClickListener(v -> onSelect.onTabSelected(1));
        termBtn.setOnClickListener(v -> onSelect.onTabSelected(2));
        filesBtn.setOnClickListener(v -> onSelect.onTabSelected(3));
        settingsBtn.setOnClickListener(v -> {
            onSelect.onTabSelected(4);
            onSettingsReset.run();
        });

        bar.addView(hubBtn);
        bar.addView(browserBtn);
        bar.addView(termBtn);
        bar.addView(filesBtn);
        bar.addView(settingsBtn);
        this.view = bar;
    }

    public void setSelected(int index) {
        style(hubBtn, index == 0);
        style(browserBtn, index == 1);
        style(termBtn, index == 2);
        style(filesBtn, index == 3);
        style(settingsBtn, index == 4);
    }

    private static void style(Button b, boolean sel) {
        b.setSelected(sel);
        b.setBackgroundColor(sel ? UiTheme.PRIMARY : UiTheme.BTN);
        b.setTextColor(UiTheme.TEXT);
    }
}
