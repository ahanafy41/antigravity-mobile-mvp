package com.ahmed.agyhub.mobile.files;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;

import com.ahmed.agyhub.mobile.ui.UiTheme;

import java.io.File;
import java.util.List;

/** Accessible dialogs for file/folder actions, creation, renaming, search, and root switching. */
public final class FileActionDialogs {

    public interface Callbacks {
        void onSelectRoot(FileRootsProvider.FileRoot root);
        void onOpenTextEditor(File file);
        void onStageClipboard(File file, boolean move);
        void onCopyLinuxPath(File file);
        void onChanged();
        void onSetFilter(String query);
    }

    private FileActionDialogs() {}

    public static void showRootPicker(Activity a, List<FileRootsProvider.FileRoot> roots, Callbacks cb) {
        String[] labels = new String[roots.size()];
        for (int i = 0; i < roots.size(); i++) labels[i] = roots.get(i).label;
        new AlertDialog.Builder(a).setTitle("اختر مكان التخزين").setItems(labels, (d, i) -> cb.onSelectRoot(roots.get(i)))
                .setNegativeButton("إلغاء", null).show();
    }

    public static void showNewEntryDialog(Activity a, File dir, Callbacks cb) {
        String[] opts = { "مجلد جديد", "ملف نصي جديد" };
        new AlertDialog.Builder(a).setTitle("إنشاء جديد").setItems(opts, (d, which) -> promptName(a,
                which == 0 ? "اسم المجلد الجديد" : "اسم الملف الجديد", "", name -> {
                    try {
                        boolean ok = which == 0 ? FileOpsEngine.createDir(dir, name) : FileOpsEngine.createEmptyFile(dir, name);
                        Toast.makeText(a, ok ? "تم الإنشاء بنجاح" : "فشل الإنشاء (تحقق من الاسم)", Toast.LENGTH_SHORT).show();
                        if (ok) cb.onChanged();
                    } catch (Exception e) { Toast.makeText(a, "خطأ: " + e.getMessage(), Toast.LENGTH_SHORT).show(); }
                })).setNegativeButton("إلغاء", null).show();
    }

    public static void showItemMenu(Activity a, File target, Callbacks cb) {
        boolean isDir = target.isDirectory();
        String[] opts = isDir
                ? new String[]{ "نسخ مسار لينكس", "نسخ المجلد", "قص المجلد", "إعادة تسمية", "حذف المجلد" }
                : new String[]{ "عرض وتعديل بالأسطر", "فتح بتطبيق خارجي", "مشاركة الملف", "نسخ مسار لينكس", "نسخ الملف", "قص الملف", "إعادة تسمية", "حذف الملف" };
        new AlertDialog.Builder(a).setTitle(target.getName()).setItems(opts, (d, w) -> {
            if (isDir) {
                if (w == 0) cb.onCopyLinuxPath(target);
                else if (w == 1) cb.onStageClipboard(target, false);
                else if (w == 2) cb.onStageClipboard(target, true);
                else if (w == 3) promptRename(a, target, cb);
                else if (w == 4) confirmDelete(a, target, cb);
            } else {
                if (w == 0) cb.onOpenTextEditor(target);
                else if (w == 1) FileIntentHelper.openWithExternalApp(a, target);
                else if (w == 2) FileIntentHelper.shareFile(a, target);
                else if (w == 3) cb.onCopyLinuxPath(target);
                else if (w == 4) cb.onStageClipboard(target, false);
                else if (w == 5) cb.onStageClipboard(target, true);
                else if (w == 6) promptRename(a, target, cb);
                else if (w == 7) confirmDelete(a, target, cb);
            }
        }).setNegativeButton("إلغاء", null).show();
    }

    public static void promptSearch(Activity a, String current, Callbacks cb) {
        promptName(a, "تصفية الملفات بالاسم (اتركه فارغاً لإلغاء البحث)", current == null ? "" : current, cb::onSetFilter);
    }

    private static void promptRename(Activity a, File target, Callbacks cb) {
        promptName(a, "إعادة تسمية", target.getName(), name -> {
            boolean ok = FileOpsEngine.rename(target, name);
            Toast.makeText(a, ok ? "تمت إعادة التسمية" : "تعذرت إعادة التسمية", Toast.LENGTH_SHORT).show();
            if (ok) cb.onChanged();
        });
    }

    private static void confirmDelete(Activity a, File target, Callbacks cb) {
        new AlertDialog.Builder(a).setTitle("تأكيد الحذف")
                .setMessage("هل أنت متأكد من حذف \"" + target.getName() + "\" نهائياً؟")
                .setPositiveButton("حذف", (d, w) -> {
                    boolean ok = FileOpsEngine.deleteSafely(target);
                    Toast.makeText(a, ok ? "تم الحذف" : "فشل الحذف", Toast.LENGTH_SHORT).show();
                    if (ok) cb.onChanged();
                }).setNegativeButton("إلغاء", null).show();
    }

    private interface NameConsumer { void accept(String value); }
    private static void promptName(Activity a, String title, String initial, NameConsumer onOk) {
        EditText ed = new EditText(a); ed.setText(initial); ed.setMinHeight(UiTheme.dp(a, 48));
        new AlertDialog.Builder(a).setTitle(title).setView(ed)
                .setPositiveButton("موافق", (d, w) -> onOk.accept(ed.getText().toString().trim()))
                .setNegativeButton("إلغاء", null).show();
    }
}
