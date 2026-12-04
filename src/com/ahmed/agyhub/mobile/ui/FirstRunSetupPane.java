package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

public final class FirstRunSetupPane {

    public final View view;
    public final ProgressBar progressBar;
    public final TextView statusText;
    public final Button retryBtn;

    public FirstRunSetupPane(Activity a, Runnable onRetry, Runnable onSkip) {
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout pane = new LinearLayout(a);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setGravity(Gravity.CENTER_VERTICAL);
        pane.setPadding(UiTheme.dp(a, 20), UiTheme.dp(a, 24), UiTheme.dp(a, 20), UiTheme.dp(a, 24));

        TextView title = new TextView(a);
        title.setText("التجهيز السريع لـ Antigravity");
        title.setTextColor(UiTheme.ACCENT); title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        pane.addView(title);

        TextView sub = new TextView(a);
        sub.setText("نجهّز الآن النواة الخفيفة والأدوات الأساسية فقط لبدء سريع وبدون انتظار طويل (حوالي دقيقة واحدة).");
        sub.setTextColor(UiTheme.MUTED); sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiTheme.dp(a, 10); sub.setLayoutParams(subLp);
        pane.addView(sub);

        progressBar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100); progressBar.setProgress(0);
        progressBar.setContentDescription("نسبة التجهيز: 0 بالمئة");
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(a, 18));
        pbLp.topMargin = UiTheme.dp(a, 16); progressBar.setLayoutParams(pbLp);
        pane.addView(progressBar);

        statusText = new TextView(a);
        statusText.setText("جاهز للبدء..."); statusText.setTextColor(UiTheme.TEXT);
        statusText.setBackgroundColor(UiTheme.SURFACE); statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        statusText.setPadding(UiTheme.dp(a, 14), UiTheme.dp(a, 14), UiTheme.dp(a, 14), UiTheme.dp(a, 14));
        statusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = UiTheme.dp(a, 12); statusText.setLayoutParams(stLp);
        pane.addView(statusText);

        TextView guide = new TextView(a);
        guide.setText("ماذا ستحصل عليه بعد لحظات؟\n• واجهة ذكاء اصطناعي كاملة متوافقة مع قارئ الشاشة والصوت.\n• تيرمينال لينكس سطري تضغط على أي سطر فيه لنسخه مباشرة.\n• جسر أندرويد (23 أداة) للتحكم الآمن في هاتفك.\n• باقات اختيارية في الإعدادات (Node.js، الميديا و FFmpeg، المترجمات) تثبّتها وقت الحاجة فقط.");
        guide.setTextColor(UiTheme.MUTED); guide.setBackgroundColor(UiTheme.PANEL_BG);
        guide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        guide.setPadding(UiTheme.dp(a, 14), UiTheme.dp(a, 12), UiTheme.dp(a, 14), UiTheme.dp(a, 12));
        LinearLayout.LayoutParams wgLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wgLp.topMargin = UiTheme.dp(a, 14); guide.setLayoutParams(wgLp);
        pane.addView(guide);

        retryBtn = UiTheme.makeFullWidthButton(a, "إعادة محاولة التجهيز السريع", UiTheme.PRIMARY);
        retryBtn.setVisibility(View.GONE);
        retryBtn.setOnClickListener(v -> onRetry.run());
        pane.addView(retryBtn);

        Button skipBtn = UiTheme.makeFullWidthButton(a, "تخطي الآن وفتح الوضع الأساسي بدون لينكس", UiTheme.BTN);
        skipBtn.setOnClickListener(v -> onSkip.run());
        pane.addView(skipBtn);

        scroll.addView(pane);
        this.view = scroll;
    }

    public void resetPrompt() {
        retryBtn.setVisibility(View.GONE);
        progressBar.setProgress(0);
        progressBar.setContentDescription("نسبة التجهيز: 0 بالمئة");
        statusText.setText("في انتظار موافقتك لبدء التجهيز السريع...");
    }
}
