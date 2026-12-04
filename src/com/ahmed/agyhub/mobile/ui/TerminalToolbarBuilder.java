package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.graphics.Color;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

public final class TerminalToolbarBuilder {

    public interface Actions {
        void onRun(boolean inTmux);
        void onStop();
        void onLastOutput();
        void onCopyAll();
        void onClear();
        void onExecPreset(String cmd);
    }

    private TerminalToolbarBuilder() {
    }

    public static EditText buildInput(Activity activity, Runnable onEnter) {
        EditText in = new EditText(activity);
        in.setHint("اكتب أمر لينكس هنا (مثل: agy-android wifi-info أو agy-android apps)");
        in.setHintTextColor(Color.parseColor("#94A3B8"));
        in.setTextColor(UiTheme.TEXT); in.setBackgroundColor(UiTheme.SURFACE);
        in.setPadding(UiTheme.dp(activity, 12), UiTheme.dp(activity, 12), UiTheme.dp(activity, 12), UiTheme.dp(activity, 12));
        in.setMinHeight(UiTheme.dp(activity, 48)); in.setSingleLine(true); in.setImeOptions(EditorInfo.IME_ACTION_SEND);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiTheme.dp(activity, 8); in.setLayoutParams(lp);
        in.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                onEnter.run(); return true;
            }
            return false;
        });
        return in;
    }

    public static LinearLayout buildPrimaryRow(Activity activity, Actions actions) {
        LinearLayout row = makeRow(activity, 6);
        Button runBtn = UiTheme.makeEqualActionButton(activity, "تنفيذ", "تنفيذ الأمر المكتوب", UiTheme.PRIMARY);
        runBtn.setOnClickListener(v -> actions.onRun(false));
        Button stopBtn = UiTheme.makeEqualActionButton(activity, "إيقاف", "إيقاف الأمر الجاري", UiTheme.DANGER);
        stopBtn.setOnClickListener(v -> actions.onStop());
        Button lastBtn = UiTheme.makeEqualActionButton(activity, "آخر مخرج", "قراءة آخر سطر مخرج", UiTheme.SUCCESS);
        lastBtn.setOnClickListener(v -> actions.onLastOutput());
        Button copyBtn = UiTheme.makeEqualActionButton(activity, "نسخ الكل", "نسخ كل مخرجات التيرمينال", UiTheme.BTN);
        copyBtn.setOnClickListener(v -> actions.onCopyAll());
        Button clearBtn = UiTheme.makeEqualActionButton(activity, "مسح", "مسح شاشة التيرمينال", UiTheme.BTN);
        clearBtn.setOnClickListener(v -> actions.onClear());
        row.addView(runBtn); row.addView(stopBtn); row.addView(lastBtn); row.addView(copyBtn); row.addView(clearBtn);
        return row;
    }

    public static LinearLayout buildTmuxRow(Activity activity, Actions actions) {
        LinearLayout row = makeRow(activity, 4);
        Button runTmux = UiTheme.makeEqualActionButton(activity, "تشغيل في tmux", "تشغيل الأمر في جلسة tmux خلفية", UiTheme.SUCCESS);
        runTmux.setOnClickListener(v -> actions.onRun(true));
        Button listTmux = UiTheme.makeEqualActionButton(activity, "جلسات tmux", "عرض جلسات tmux النشطة", UiTheme.BTN);
        listTmux.setOnClickListener(v -> actions.onExecPreset("tmux ls 2>&1 || echo 'لا توجد جلسات tmux نشطة حالياً.'"));
        Button readTmux = UiTheme.makeEqualActionButton(activity, "قراءة tmux", "عرض آخر مخرجات جلسة agy-bg", UiTheme.BTN);
        readTmux.setOnClickListener(v -> actions.onExecPreset("tmux capture-pane -pt agy-bg -S -40 2>&1 || echo 'جلسة agy-bg غير موجودة.'"));
        row.addView(runTmux); row.addView(listTmux); row.addView(readTmux);
        return row;
    }

    private static LinearLayout makeRow(Activity activity, int topMarginDp) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiTheme.dp(activity, topMarginDp);
        row.setLayoutParams(lp);
        return row;
    }
}
