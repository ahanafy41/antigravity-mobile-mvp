package com.ahmed.agyhub.mobile.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Shared dark-mode accessible UI theme and widget builders for Nexus Shell.
 */
public final class UiTheme {

    public static final int BG = Color.parseColor("#0F172A");
    public static final int SURFACE = Color.parseColor("#1E293B");
    public static final int PANEL_BG = Color.parseColor("#162033");
    public static final int CONSOLE_BG = Color.parseColor("#020617");
    public static final int BTN = Color.parseColor("#334155");
    public static final int PRIMARY = Color.parseColor("#2563EB");
    public static final int DANGER = Color.parseColor("#991B1B");
    public static final int SUCCESS = Color.parseColor("#166534");
    public static final int TEXT = Color.parseColor("#F8FAFC");
    public static final int MUTED = Color.parseColor("#CBD5E1");
    public static final int ACCENT = Color.parseColor("#38BDF8");

    private UiTheme() {}

    public static int dp(Context ctx, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                ctx.getResources().getDisplayMetrics()
        ));
    }

    public static Button makeTabButton(Context ctx, String label, String contentDesc) {
        Button btn = new Button(ctx);
        btn.setText(label);
        btn.setContentDescription(contentDesc);
        btn.setAllCaps(false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setMinHeight(dp(ctx, 48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(ctx, 3), dp(ctx, 2), dp(ctx, 3), dp(ctx, 2));
        btn.setLayoutParams(lp);
        return btn;
    }

    public static Button makeCompactButton(Context ctx, String label, String contentDesc, int bgColor) {
        Button btn = new Button(ctx);
        btn.setText(label);
        btn.setContentDescription(contentDesc);
        btn.setTextColor(TEXT);
        btn.setBackgroundColor(bgColor);
        btn.setAllCaps(false);
        btn.setMinWidth(dp(ctx, 48));
        btn.setMinHeight(dp(ctx, 48));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setPadding(dp(ctx, 6), dp(ctx, 4), dp(ctx, 6), dp(ctx, 4));
        return btn;
    }

    public static Button makeEqualActionButton(Context ctx, String label, String contentDesc, int bgColor) {
        Button btn = makeCompactButton(ctx, label, contentDesc, bgColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(ctx, 2), 0, dp(ctx, 2), 0);
        btn.setLayoutParams(lp);
        return btn;
    }

    public static Button makeFullWidthButton(Context ctx, String label, int bgColor) {
        Button btn = new Button(ctx);
        btn.setText(label);
        btn.setTextColor(TEXT);
        btn.setBackgroundColor(bgColor);
        btn.setAllCaps(false);
        btn.setMinHeight(dp(ctx, 50));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        btn.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 8);
        btn.setLayoutParams(lp);
        return btn;
    }

    public static Button makeMenuCategoryButton(Context ctx, String label) {
        Button btn = makeFullWidthButton(ctx, label, SURFACE);
        btn.setMinHeight(dp(ctx, 58));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        return btn;
    }

    public static TextView makeSectionHeading(Context ctx, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(ACCENT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) {
            tv.setAccessibilityHeading(true);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 12);
        lp.bottomMargin = dp(ctx, 4);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static TextView makeOutputBox(Context ctx, String initial) {
        TextView tv = new TextView(ctx);
        tv.setBackgroundColor(CONSOLE_BG);
        tv.setTextColor(MUTED);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 10), dp(ctx, 10));
        tv.setTextIsSelectable(true);
        tv.setText(initial);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 10);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static ScrollView makeSubScroll(Context ctx) {
        ScrollView sv = new ScrollView(ctx);
        sv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return sv;
    }

    public static LinearLayout makeSubColumn(Context ctx) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 24));
        return col;
    }

    public static void copyToClipboard(Context ctx, String label, String text) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(ctx, "تم النسخ إلى الحافظة", Toast.LENGTH_SHORT).show();
        }
    }
}
