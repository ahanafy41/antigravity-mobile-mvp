package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.LinuxEnv;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * Controller for Tab 1 (Screen-reader accessible line-by-line Debian Terminal & tmux).
 */
public final class TerminalController {

    private static final int MAX_TERM_LINES = 1500;

    private final Activity activity;
    private final View rootView;
    private final TextView termStatusText;
    private final ListView termListView;
    private final ArrayList<String> termLines = new ArrayList<>();
    private final ArrayAdapter<String> termAdapter;
    private final EditText termInput;
    private volatile Process activeTermProcess = null;

    public TerminalController(Activity activity) {
        this.activity = activity;

        LinearLayout pane = new LinearLayout(activity);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setPadding(UiTheme.dp(activity, 8), UiTheme.dp(activity, 8),
                UiTheme.dp(activity, 8), UiTheme.dp(activity, 8));
        pane.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        termStatusText = new TextView(activity);
        termStatusText.setText("تيرمينال لينكس جاهز في /root/workspace. اسحب للقراءة سطراً بسطر، واضغط على أي سطر لنسخه.");
        termStatusText.setTextColor(UiTheme.MUTED);
        termStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        termStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        termStatusText.setPadding(UiTheme.dp(activity, 4), UiTheme.dp(activity, 4),
                UiTheme.dp(activity, 4), UiTheme.dp(activity, 8));
        pane.addView(termStatusText);

        termLines.add("مرحباً بك في تيرمينال Debian لينكس (/root/workspace).");
        termLines.add("كل سطر هنا عنصر مستقل لقارئ الشاشة، والضغط عليه ينسخه مباشرة.");

        termListView = new ListView(activity);
        termListView.setBackgroundColor(UiTheme.CONSOLE_BG);
        termListView.setDivider(new ColorDrawable(UiTheme.SURFACE));
        termListView.setDividerHeight(UiTheme.dp(activity, 1));
        termListView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        termAdapter = new ArrayAdapter<String>(activity, android.R.layout.simple_list_item_1, termLines) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv;
                if (convertView instanceof TextView) {
                    tv = (TextView) convertView;
                } else {
                    tv = new TextView(activity);
                    tv.setTypeface(Typeface.MONOSPACE);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    tv.setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 8),
                            UiTheme.dp(activity, 10), UiTheme.dp(activity, 8));
                    tv.setMinHeight(UiTheme.dp(activity, 40));
                    tv.setGravity(Gravity.CENTER_VERTICAL);
                    tv.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
                }
                String line = getItem(position);
                if (line == null) line = "";
                tv.setText(line);
                if (line.startsWith("root@debian:") || line.startsWith("$ ")) {
                    tv.setTextColor(UiTheme.ACCENT);
                } else if (line.startsWith("[خطأ")) {
                    tv.setTextColor(Color.parseColor("#FCA5A5"));
                } else {
                    tv.setTextColor(Color.parseColor("#E2E8F0"));
                }
                return tv;
            }
        };
        termListView.setAdapter(termAdapter);
        termListView.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < termLines.size()) {
                String line = termLines.get(position);
                UiTheme.copyToClipboard(activity, "سطر من التيرمينال", line);
                String preview = line.length() > 70 ? line.substring(0, 70) + "..." : line;
                termStatusText.setText("تم نسخ السطر: " + preview);
            }
        });
        pane.addView(termListView);

        termInput = new EditText(activity);
        termInput.setHint("اكتب أمر لينكس هنا (مثل: agy-android wifi-info أو agy-android apps)");
        termInput.setHintTextColor(Color.parseColor("#94A3B8"));
        termInput.setTextColor(UiTheme.TEXT);
        termInput.setBackgroundColor(UiTheme.SURFACE);
        termInput.setPadding(UiTheme.dp(activity, 12), UiTheme.dp(activity, 12),
                UiTheme.dp(activity, 12), UiTheme.dp(activity, 12));
        termInput.setMinHeight(UiTheme.dp(activity, 48));
        termInput.setSingleLine(true);
        termInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inLp.topMargin = UiTheme.dp(activity, 8);
        termInput.setLayoutParams(inLp);
        termInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN)) {
                runInputCommand(false);
                return true;
            }
            return false;
        });
        pane.addView(termInput);

        LinearLayout actions1 = new LinearLayout(activity);
        actions1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams act1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        act1Lp.topMargin = UiTheme.dp(activity, 6);
        actions1.setLayoutParams(act1Lp);

        Button runBtn = UiTheme.makeEqualActionButton(activity, "تنفيذ", "تنفيذ الأمر المكتوب", UiTheme.PRIMARY);
        runBtn.setOnClickListener(v -> runInputCommand(false));

        Button stopCmdBtn = UiTheme.makeEqualActionButton(activity, "إيقاف", "إيقاف الأمر الجاري", UiTheme.DANGER);
        stopCmdBtn.setOnClickListener(v -> stopActiveCommand());

        Button lastOutBtn = UiTheme.makeEqualActionButton(activity, "آخر مخرج", "قراءة آخر سطر مخرج", UiTheme.SUCCESS);
        lastOutBtn.setOnClickListener(v -> announceLastOutput());

        Button copyAllBtn = UiTheme.makeEqualActionButton(activity, "نسخ الكل", "نسخ كل مخرجات التيرمينال", UiTheme.BTN);
        copyAllBtn.setOnClickListener(v -> {
            StringBuilder all = new StringBuilder();
            for (String l : termLines) all.append(l).append('\n');
            UiTheme.copyToClipboard(activity, "كل مخرجات التيرمينال", all.toString());
            termStatusText.setText("تم نسخ جميع الأسطر (" + termLines.size() + " سطر).");
        });

        Button clearBtn = UiTheme.makeEqualActionButton(activity, "مسح", "مسح شاشة التيرمينال", UiTheme.BTN);
        clearBtn.setOnClickListener(v -> {
            termLines.clear();
            termAdapter.notifyDataSetChanged();
            termStatusText.setText("تم مسح شاشة التيرمينال.");
        });

        actions1.addView(runBtn);
        actions1.addView(stopCmdBtn);
        actions1.addView(lastOutBtn);
        actions1.addView(copyAllBtn);
        actions1.addView(clearBtn);
        pane.addView(actions1);

        LinearLayout actions2 = new LinearLayout(activity);
        actions2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams act2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        act2Lp.topMargin = UiTheme.dp(activity, 4);
        actions2.setLayoutParams(act2Lp);

        Button runTmuxBtn = UiTheme.makeEqualActionButton(activity, "تشغيل في tmux",
                "تشغيل الأمر في جلسة tmux خلفية مستمرة", UiTheme.SUCCESS);
        runTmuxBtn.setOnClickListener(v -> runInputCommand(true));

        Button listTmuxBtn = UiTheme.makeEqualActionButton(activity, "جلسات tmux",
                "عرض جلسات tmux النشطة في الخلفية", UiTheme.BTN);
        listTmuxBtn.setOnClickListener(v -> executeCommand(
                "tmux ls 2>&1 || echo 'لا توجد جلسات tmux نشطة حالياً.'"));

        Button captureTmuxBtn = UiTheme.makeEqualActionButton(activity, "قراءة tmux",
                "عرض آخر مخرجات جلسة tmux الخلفية agy-bg", UiTheme.BTN);
        captureTmuxBtn.setOnClickListener(v -> executeCommand(
                "tmux capture-pane -pt agy-bg -S -40 2>&1 || echo 'جلسة agy-bg غير موجودة.'"));

        actions2.addView(runTmuxBtn);
        actions2.addView(listTmuxBtn);
        actions2.addView(captureTmuxBtn);
        pane.addView(actions2);

        this.rootView = pane;
    }

    public View getView() {
        return rootView;
    }

    public void appendLine(String line) {
        if (line == null) return;
        activity.runOnUiThread(() -> {
            while (termLines.size() >= MAX_TERM_LINES) {
                termLines.remove(0);
            }
            termLines.add(line);
            termAdapter.notifyDataSetChanged();
            if (!termLines.isEmpty()) {
                termListView.setSelection(termLines.size() - 1);
            }
        });
    }

    public void stopActiveCommand() {
        Process p = activeTermProcess;
        activeTermProcess = null;
        if (p != null) {
            p.destroy();
            p.destroyForcibly();
            appendLine("[تم إيقاف الأمر]");
            activity.runOnUiThread(() -> termStatusText.setText("تم إيقاف الأمر الجاري."));
        }
    }

    private void runInputCommand(boolean inTmux) {
        String cmd = termInput.getText().toString().trim();
        if (cmd.isEmpty()) return;
        termInput.setText("");

        if (inTmux) {
            String escaped = cmd.replace("'", "'\\''");
            String tmuxCmd = "if tmux has-session -t agy-bg 2>/dev/null; then "
                    + "tmux send-keys -t agy-bg '" + escaped + "' Enter; "
                    + "else tmux new-session -d -s agy-bg -c /root/workspace \"bash -lc '" + escaped + "; exec bash'\"; fi "
                    + "&& echo 'تم إرسال الأمر إلى جلسة tmux الخلفية (agy-bg).'";
            executeCommand(tmuxCmd);
        } else {
            executeCommand(cmd);
        }
    }

    private void executeCommand(String cmd) {
        if (!LinuxEnv.isInstalled(activity)) {
            termStatusText.setText("بيئة Debian غير مثبتة بعد.");
            appendLine("تنبيه: يرجى تثبيت بيئة Debian من الإعدادات أولاً.");
            return;
        }
        if (activeTermProcess != null) {
            termStatusText.setText("هناك أمر قيد التشغيل، أوقفه أولاً أو انتظر انتهاءه.");
            return;
        }

        termStatusText.setText("جاري تنفيذ الأمر: " + cmd);
        appendLine("root@debian:~# " + cmd);

        new Thread(() -> {
            String lastNonEmpty = null;
            int count = 0;
            try {
                Process p = LinuxEnv.startInteractiveCommand(activity, cmd);
                activeTermProcess = p;
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        appendLine(line);
                        count++;
                        if (!line.trim().isEmpty()) lastNonEmpty = line.trim();
                    }
                }
                int code = p.waitFor();
                final String summary = lastNonEmpty;
                final int lineCount = count;
                activity.runOnUiThread(() -> {
                    if (code == 0) {
                        termStatusText.setText(summary != null
                                ? "انتهى الأمر (" + lineCount + " سطر). آخر سطر: " + summary
                                : "انتهى الأمر بنجاح بدون مخرجات.");
                    } else {
                        termStatusText.setText("انتهى الأمر بكود خطأ " + code
                                + (summary != null ? ". آخر سطر: " + summary : ""));
                    }
                });
            } catch (Exception e) {
                appendLine("[خطأ] " + e.getMessage());
                activity.runOnUiThread(() -> termStatusText.setText("فشل تشغيل الأمر: " + e.getMessage()));
            } finally {
                activeTermProcess = null;
            }
        }, "agy-term-cmd").start();
    }

    private void announceLastOutput() {
        for (int i = termLines.size() - 1; i >= 0; i--) {
            String l = termLines.get(i).trim();
            if (!l.isEmpty()) {
                termStatusText.setText("آخر مخرج: " + l);
                termListView.setSelection(i);
                return;
            }
        }
        termStatusText.setText("لا توجد مخرجات بعد.");
    }
}
