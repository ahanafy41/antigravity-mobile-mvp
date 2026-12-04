package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;

public final class TerminalController implements TerminalToolbarBuilder.Actions {
    private static final int MAX_TERM_LINES = 1500;
    private final Activity activity;
    private final View rootView;
    private final TextView termStatusText;
    private final ListView termListView;
    private final ArrayList<String> termLines = new ArrayList<>();
    private final TerminalLineAdapter termAdapter;
    private final EditText termInput;
    private final TerminalCommandRunner runner;

    public TerminalController(Activity activity) {
        this.activity = activity;
        LinearLayout pane = new LinearLayout(activity);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setPadding(UiTheme.dp(activity, 8), UiTheme.dp(activity, 8), UiTheme.dp(activity, 8), UiTheme.dp(activity, 8));
        pane.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        termStatusText = new TextView(activity);
        termStatusText.setText("تيرمينال لينكس جاهز في /root/workspace. اسحب للقراءة سطراً بسطر، واضغط على أي سطر لنسخه.");
        termStatusText.setTextColor(UiTheme.MUTED); termStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        termStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        termStatusText.setPadding(UiTheme.dp(activity, 4), UiTheme.dp(activity, 4), UiTheme.dp(activity, 4), UiTheme.dp(activity, 8));
        pane.addView(termStatusText);

        termLines.add("مرحباً بك في تيرمينال Debian لينكس (/root/workspace).");
        termLines.add("كل سطر هنا عنصر مستقل لقارئ الشاشة، والضغط عليه ينسخه مباشرة.");
        termListView = new ListView(activity);
        termListView.setBackgroundColor(UiTheme.CONSOLE_BG);
        termListView.setDivider(new ColorDrawable(UiTheme.SURFACE));
        termListView.setDividerHeight(UiTheme.dp(activity, 1));
        termListView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        termAdapter = new TerminalLineAdapter(activity, termLines);
        termListView.setAdapter(termAdapter);
        termListView.setOnItemClickListener((p, v, pos, id) -> {
            if (pos >= 0 && pos < termLines.size()) {
                String line = termLines.get(pos); UiTheme.copyToClipboard(activity, "سطر من التيرمينال", line);
                termStatusText.setText("تم نسخ السطر: " + (line.length() > 70 ? line.substring(0, 70) + "..." : line));
            }
        });
        pane.addView(termListView);
        termInput = TerminalToolbarBuilder.buildInput(activity, () -> onRun(false));
        pane.addView(termInput);
        this.runner = new TerminalCommandRunner(activity, termStatusText, this::appendLine);
        pane.addView(TerminalToolbarBuilder.buildPrimaryRow(activity, this));
        pane.addView(TerminalToolbarBuilder.buildTmuxRow(activity, this));
        this.rootView = pane;
    }

    public View getView() { return rootView; }
    public void stopActiveCommand() { runner.stopActive(); }
    public void appendLine(String line) {
        if (line == null) return;
        activity.runOnUiThread(() -> {
            while (termLines.size() >= MAX_TERM_LINES) termLines.remove(0);
            termLines.add(line); termAdapter.notifyDataSetChanged();
            if (!termLines.isEmpty()) termListView.setSelection(termLines.size() - 1);
        });
    }
    @Override public void onRun(boolean inTmux) {
        String cmd = termInput.getText().toString().trim(); if (cmd.isEmpty()) return;
        termInput.setText(""); runner.execute(inTmux ? TerminalCommandRunner.wrapInTmux(cmd) : cmd);
    }
    @Override public void onStop() { runner.stopActive(); }
    @Override public void onExecPreset(String cmd) { runner.execute(cmd); }
    @Override public void onCopyAll() {
        StringBuilder all = new StringBuilder(); for (String l : termLines) all.append(l).append('\n');
        UiTheme.copyToClipboard(activity, "كل مخرجات التيرمينال", all.toString());
        termStatusText.setText("تم نسخ جميع الأسطر (" + termLines.size() + " سطر).");
    }
    @Override public void onClear() { termLines.clear(); termAdapter.notifyDataSetChanged(); termStatusText.setText("تم مسح شاشة التيرمينال."); }
    @Override public void onLastOutput() {
        for (int i = termLines.size() - 1; i >= 0; i--) {
            String l = termLines.get(i).trim();
            if (!l.isEmpty()) { termStatusText.setText("آخر مخرج: " + l); termListView.setSelection(i); return; }
        }
        termStatusText.setText("لا توجد مخرجات بعد.");
    }
}
