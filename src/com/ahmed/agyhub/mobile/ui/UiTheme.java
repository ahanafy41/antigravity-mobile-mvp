package com.ahmed.agyhub.mobile.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    public static Button makeTabButton(Context c, String l, String d) { return UiButtons.makeTabButton(c, l, d); }
    public static Button makeCompactButton(Context c, String l, String d, int bg) { return UiButtons.makeCompactButton(c, l, d, bg); }
    public static Button makeEqualActionButton(Context c, String l, String d, int bg) { return UiButtons.makeEqualActionButton(c, l, d, bg); }
    public static Button makeFullWidthButton(Context c, String l, int bg) { return UiButtons.makeFullWidthButton(c, l, bg); }
    public static Button makeMenuCategoryButton(Context c, String l) { return UiButtons.makeMenuCategoryButton(c, l); }
    public static TextView makeSectionHeading(Context c, String t) { return UiLayouts.makeSectionHeading(c, t); }
    public static TextView makeOutputBox(Context c, String i) { return UiLayouts.makeOutputBox(c, i); }
    public static ScrollView makeSubScroll(Context c) { return UiLayouts.makeSubScroll(c); }
    public static LinearLayout makeSubColumn(Context c) { return UiLayouts.makeSubColumn(c); }

    public static void copyToClipboard(Context ctx, String label, String text) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(ctx, "تم النسخ إلى الحافظة", Toast.LENGTH_SHORT).show();
        }
    }
}
