package com.ahmed.agyhub.mobile.files;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import com.ahmed.agyhub.mobile.core.FileManagerPolicy;
import com.ahmed.agyhub.mobile.ui.UiTheme;
import java.io.File;
import java.util.List;

/** Accessible line-by-line text viewer and editor for TalkBack / Jieshuo users. */
public final class LineTextEditorDialog {
    private final Activity activity;
    private final File file;
    private final List<String> lines;
    private final LineTextEditorAdapter adapter;
    private final Runnable onSaved;
    private boolean dirty = false;
    private TextView headerView;
    private ListView listView;
    private AlertDialog dialog;

    private LineTextEditorDialog(Activity a, File file, String initialText, Runnable onSaved) {
        this.activity = a; this.file = file; this.onSaved = onSaved;
        this.lines = FileManagerPolicy.splitLines(initialText);
        this.adapter = new LineTextEditorAdapter(a, lines);
    }

    public static void show(Activity a, File file, String initialText, Runnable onSaved) {
        new LineTextEditorDialog(a, file, initialText, onSaved).open();
    }

    private void open() {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiTheme.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        headerView = new TextView(activity); headerView.setTextColor(UiTheme.ACCENT);
        headerView.setPadding(UiTheme.dp(activity, 12), UiTheme.dp(activity, 8), UiTheme.dp(activity, 12), UiTheme.dp(activity, 6));
        headerView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); root.addView(headerView);
        LinearLayout bar = new LinearLayout(activity); bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(UiTheme.dp(activity, 4), UiTheme.dp(activity, 4), UiTheme.dp(activity, 4), UiTheme.dp(activity, 4));
        Button saveBtn = UiTheme.makeEqualActionButton(activity, "حفظ", "حفظ التعديلات في الملف", UiTheme.SUCCESS);
        Button gotoBtn = UiTheme.makeEqualActionButton(activity, "سطر #", "الانتقال إلى رقم سطر محدد", UiTheme.BTN);
        Button addBtn = UiTheme.makeEqualActionButton(activity, "+ سطر", "إضافة سطر جديد في النهاية", UiTheme.PRIMARY);
        Button rawBtn = UiTheme.makeEqualActionButton(activity, "كامل", "تعديل النص الكامل في مربع واحد", UiTheme.BTN);
        Button closeBtn = UiTheme.makeEqualActionButton(activity, "إغلاق", "إغلاق المحرر", UiTheme.DANGER);
        saveBtn.setOnClickListener(v -> saveFile());
        gotoBtn.setOnClickListener(v -> LineEditorPrompts.showGoToLine(activity, lines.size(), i -> {
            listView.setSelection(i); Toast.makeText(activity, "سطر " + (i + 1), Toast.LENGTH_SHORT).show();
        }));
        addBtn.setOnClickListener(v -> editOrInsert(lines.size(), true));
        rawBtn.setOnClickListener(v -> LineEditorPrompts.showRawEditor(activity, lines, txt -> {
            lines.clear(); lines.addAll(FileManagerPolicy.splitLines(txt)); markDirty();
        }));
        closeBtn.setOnClickListener(v -> attemptClose());
        bar.addView(saveBtn); bar.addView(gotoBtn); bar.addView(addBtn); bar.addView(rawBtn); bar.addView(closeBtn);
        root.addView(bar);

        listView = new ListView(activity);
        listView.setAdapter(adapter); listView.setBackgroundColor(UiTheme.CONSOLE_BG);
        listView.setDividerHeight(UiTheme.dp(activity, 1));
        listView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(activity, 420)));
        listView.setOnItemClickListener((p, v, pos, id) -> LineEditorPrompts.showLineMenu(activity, pos, lines,
                () -> editOrInsert(pos, false), () -> editOrInsert(pos + 1, true),
                () -> { lines.remove(pos); if (lines.isEmpty()) lines.add(""); markDirty(); }));
        root.addView(listView); updateHeader();
        dialog = new AlertDialog.Builder(activity).setView(root).setCancelable(false).create();
        dialog.show();
    }

    private void editOrInsert(int index, boolean insert) {
        String title = insert ? ("إضافة سطر " + (index + 1)) : ("تعديل سطر " + (index + 1));
        LineEditorPrompts.showEditLine(activity, title, insert ? "" : lines.get(index), val -> {
            if (insert) lines.add(Math.min(index, lines.size()), val); else lines.set(index, val);
            markDirty();
        });
    }

    private void saveFile() {
        try {
            FileTextIo.writeTextUtf8(file, FileManagerPolicy.joinLines(lines));
            dirty = false; updateHeader(); Toast.makeText(activity, "تم حفظ الملف بنجاح", Toast.LENGTH_SHORT).show();
            if (onSaved != null) onSaved.run();
        } catch (Exception e) { Toast.makeText(activity, "فشل الحفظ: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    private void attemptClose() {
        if (!dirty) { dialog.dismiss(); return; }
        new AlertDialog.Builder(activity).setTitle("تعديلات غير محفوظة").setMessage("هل تريد حفظ التعديلات قبل الإغلاق؟")
                .setPositiveButton("حفظ وإغلاق", (d, w) -> { saveFile(); dialog.dismiss(); })
                .setNeutralButton("إغلاق بدون حفظ", (d, w) -> dialog.dismiss())
                .setNegativeButton("رجوع", null).show();
    }

    private void markDirty() { dirty = true; adapter.notifyDataSetChanged(); updateHeader(); }
    private void updateHeader() { headerView.setText(file.getName() + " — " + lines.size() + " سطر" + (dirty ? " (معدّل)" : "")); }
}
