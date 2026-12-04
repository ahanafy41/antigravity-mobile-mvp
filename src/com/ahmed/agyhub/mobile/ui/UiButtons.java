package com.ahmed.agyhub.mobile.ui;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

public final class UiButtons {

    private UiButtons() {
    }

    public static Button makeTabButton(Context ctx, String label, String contentDesc) {
        Button btn = new Button(ctx);
        btn.setText(label);
        btn.setContentDescription(contentDesc);
        btn.setAllCaps(false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setMinHeight(UiTheme.dp(ctx, 48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(UiTheme.dp(ctx, 3), UiTheme.dp(ctx, 2), UiTheme.dp(ctx, 3), UiTheme.dp(ctx, 2));
        btn.setLayoutParams(lp);
        return btn;
    }

    public static Button makeCompactButton(Context ctx, String label, String contentDesc, int bgColor) {
        Button btn = new Button(ctx);
        btn.setText(label);
        btn.setContentDescription(contentDesc);
        btn.setTextColor(UiTheme.TEXT);
        btn.setBackgroundColor(bgColor);
        btn.setAllCaps(false);
        btn.setMinWidth(UiTheme.dp(ctx, 48));
        btn.setMinHeight(UiTheme.dp(ctx, 48));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setPadding(UiTheme.dp(ctx, 6), UiTheme.dp(ctx, 4), UiTheme.dp(ctx, 6), UiTheme.dp(ctx, 4));
        return btn;
    }

    public static Button makeEqualActionButton(Context ctx, String label, String contentDesc, int bgColor) {
        Button btn = makeCompactButton(ctx, label, contentDesc, bgColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(UiTheme.dp(ctx, 2), 0, UiTheme.dp(ctx, 2), 0);
        btn.setLayoutParams(lp);
        return btn;
    }

    public static Button makeFullWidthButton(Context ctx, String label, int bgColor) {
        Button btn = new Button(ctx);
        btn.setText(label);
        btn.setTextColor(UiTheme.TEXT);
        btn.setBackgroundColor(bgColor);
        btn.setAllCaps(false);
        btn.setMinHeight(UiTheme.dp(ctx, 50));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        btn.setPadding(UiTheme.dp(ctx, 14), UiTheme.dp(ctx, 10), UiTheme.dp(ctx, 14), UiTheme.dp(ctx, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiTheme.dp(ctx, 8);
        btn.setLayoutParams(lp);
        return btn;
    }

    public static Button makeMenuCategoryButton(Context ctx, String label) {
        Button btn = makeFullWidthButton(ctx, label, UiTheme.SURFACE);
        btn.setMinHeight(UiTheme.dp(ctx, 58));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        return btn;
    }
}
