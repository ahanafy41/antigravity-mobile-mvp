package com.ahmed.agyhub.mobile.files;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.Toast;

import com.ahmed.agyhub.mobile.core.FileManagerPolicy;
import com.ahmed.agyhub.mobile.ui.UiTheme;

import java.util.List;

/** Dialog prompts used by LineTextEditorDialog (keeps each class <= 100 lines). */
public final class LineEditorPrompts {

    public interface TextCallback { void onText(String text); }
    public interface IntCallback { void onLine(int zeroBasedIndex); }

    private LineEditorPrompts() {}

    public static void showLineMenu(Activity a, int pos, List<String> lines, Runnable onEdit, Runnable onInsert, Runnable onDelete) {
        String[] opts = { "تعديل هذا السطر", "إضافة سطر جديد بعده", "نسخ السطر للحافظة", "حذف السطر" };
        new AlertDialog.Builder(a).setTitle("سطر " + (pos + 1)).setItems(opts, (d, which) -> {
            if (which == 0) onEdit.run();
            else if (which == 1) onInsert.run();
            else if (which == 2) UiTheme.copyToClipboard(a, "line", lines.get(pos));
            else if (which == 3) onDelete.run();
        }).setNegativeButton("إلغاء", null).show();
    }

    public static void showEditLine(Activity a, String title, String initial, TextCallback cb) {
        EditText input = new EditText(a);
        input.setText(initial);
        input.setMinHeight(UiTheme.dp(a, 48));
        new AlertDialog.Builder(a).setTitle(title).setView(input)
                .setPositiveButton("تطبيق", (d, w) -> cb.onText(input.getText().toString()))
                .setNegativeButton("إلغاء", null).show();
    }

    public static void showGoToLine(Activity a, int totalLines, IntCallback cb) {
        EditText input = new EditText(a);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 - " + totalLines);
        new AlertDialog.Builder(a).setTitle("الانتقال إلى سطر").setView(input)
                .setPositiveButton("انتقال", (d, w) -> {
                    try {
                        int n = Integer.parseInt(input.getText().toString().trim());
                        if (n >= 1 && n <= totalLines) cb.onLine(n - 1);
                        else Toast.makeText(a, "رقم السطر خارج النطاق", Toast.LENGTH_SHORT).show();
                    } catch (Exception ignored) {}
                }).setNegativeButton("إلغاء", null).show();
    }

    public static void showRawEditor(Activity a, List<String> lines, TextCallback cb) {
        EditText ed = new EditText(a);
        ed.setText(FileManagerPolicy.joinLines(lines));
        ed.setMinLines(10);
        ed.setGravity(Gravity.TOP | Gravity.START);
        new AlertDialog.Builder(a).setTitle("تعديل النص الكامل").setView(ed)
                .setPositiveButton("تطبيق", (d, w) -> cb.onText(ed.getText().toString()))
                .setNegativeButton("إلغاء", null).show();
    }
}
