package com.ahmed.agyhub.mobile.files;

import android.app.Activity;
import android.os.Environment;
import android.view.View;
import android.widget.Toast;
import com.ahmed.agyhub.mobile.core.FileManagerPolicy;
import com.ahmed.agyhub.mobile.linux.LinuxPaths;
import com.ahmed.agyhub.mobile.ui.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.*;

/** Controller for the built-in accessible File Manager tab. */
public final class FileManagerController implements FileActionDialogs.Callbacks {
    private final Activity activity; private final FileListAdapter adapter; private final FileManagerView ui;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private FileRootsProvider.FileRoot currentRoot; private File currentDir, stagedFile;
    private boolean showHidden = true, stagedMove = false; private String filter = "";

    public FileManagerController(Activity activity) {
        this.activity = activity; this.adapter = new FileListAdapter(activity);
        this.ui = new FileManagerView(activity, adapter); wireEvents();
        List<FileRootsProvider.FileRoot> roots = FileRootsProvider.getRoots(activity);
        if (!roots.isEmpty()) onSelectRoot(roots.get(0));
    }

    public View getView() { return ui.root; }
    public boolean handleBack() {
        if (currentDir != null && currentRoot != null && !currentDir.equals(currentRoot.dir)) {
            File p = currentDir.getParentFile(); if (p != null) { currentDir = p; refresh(); return true; }
        }
        return false;
    }
    public void refresh() {
        if (currentDir == null) return;
        boolean needsPerm = currentRoot != null && currentRoot.requiresAllFilesPerm && !PermissionRequester.hasAllFiles(activity);
        ui.grantPermBtn.setVisibility(needsPerm ? View.VISIBLE : View.GONE); ui.hiddenBtn.setText(showHidden ? "المخفي: نعم" : "المخفي: لا");
        ui.pasteBtn.setVisibility(stagedFile != null ? View.VISIBLE : View.GONE); ui.pasteBtn.setText(stagedMove ? "نقل هنا" : "لصق هنا");
        File dir = currentDir; String q = filter; boolean hidden = showHidden;
        io.execute(() -> {
            List<File> items = FileOpsEngine.listDirectory(dir, hidden, q);
            String lp = toLinuxPath(dir);
            activity.runOnUiThread(() -> {
                adapter.setItems(items);
                ui.pathHeader.setText((currentRoot != null ? currentRoot.label + " — " : "") + lp + " (" + items.size() + ")");
                ui.emptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                ui.emptyView.setText(needsPerm ? "يرجى منح إذن الوصول لكل الملفات لعرض محتوى هذا التخزين." : "المجلد فارغ أو لا توجد نتائج مطابقة.");
            });
        });
    }

    private void wireEvents() {
        ui.rootsBtn.setOnClickListener(v -> FileActionDialogs.showRootPicker(activity, FileRootsProvider.getRoots(activity), this));
        ui.upBtn.setOnClickListener(v -> { if (!handleBack()) toast("أنت في جذر هذا المكان بالفعل"); });
        ui.newBtn.setOnClickListener(v -> FileActionDialogs.showNewEntryDialog(activity, currentDir, this));
        ui.refreshBtn.setOnClickListener(v -> refresh()); ui.hiddenBtn.setOnClickListener(v -> { showHidden = !showHidden; refresh(); });
        ui.searchBtn.setOnClickListener(v -> FileActionDialogs.promptSearch(activity, filter, this));
        ui.copyPathBtn.setOnClickListener(v -> onCopyLinuxPath(currentDir)); ui.pasteBtn.setOnClickListener(v -> executePaste());
        ui.grantPermBtn.setOnClickListener(v -> FileIntentHelper.openAllFilesPermission(activity));
        ui.listView.setOnItemClickListener((p, v, pos, id) -> { File f = adapter.getItem(pos); if (f.isDirectory()) { currentDir = f; filter = ""; refresh(); } else FileActionDialogs.showItemMenu(activity, f, this); });
        ui.listView.setOnItemLongClickListener((p, v, pos, id) -> { FileActionDialogs.showItemMenu(activity, adapter.getItem(pos), this); return true; });
    }

    @Override public void onSelectRoot(FileRootsProvider.FileRoot root) { currentRoot = root; currentDir = root.dir; filter = ""; refresh(); }
    @Override public void onStageClipboard(File file, boolean move) { stagedFile = file; stagedMove = move; toast((move ? "تم قص: " : "تم نسخ: ") + file.getName()); refresh(); }
    @Override public void onCopyLinuxPath(File file) { UiTheme.copyToClipboard(activity, "linux_path", toLinuxPath(file)); }
    @Override public void onChanged() { refresh(); }
    @Override public void onSetFilter(String query) { filter = query == null ? "" : query; refresh(); }

    @Override public void onOpenTextEditor(File file) {
        if (file.length() > FileManagerPolicy.MAX_TEXT_PREVIEW_BYTES) { toast("الملف أكبر من 256 كيلوبايت، يمكنك فتحه بتطبيق خارجي"); return; }
        io.execute(() -> {
            try {
                byte[] b = FileTextIo.readSampleBytes(file, FileManagerPolicy.MAX_TEXT_PREVIEW_BYTES);
                if (!FileManagerPolicy.isLikelyTextFile(file.getName(), b)) { activity.runOnUiThread(() -> toast("هذا ملف ثنائي (غير نصي)، اختر فتح بتطبيق خارجي")); return; }
                activity.runOnUiThread(() -> LineTextEditorDialog.show(activity, file, new String(b, StandardCharsets.UTF_8), this::refresh));
            } catch (Exception e) { activity.runOnUiThread(() -> toast("تعذر قراءة الملف: " + e.getMessage())); }
        });
    }

    private void executePaste() {
        File src = stagedFile, dst = currentDir; boolean move = stagedMove;
        if (src == null || dst == null) return;
        io.execute(() -> {
            try { FileOpsEngine.copyOrMove(src, dst, move); stagedFile = null; activity.runOnUiThread(() -> { toast(move ? "تم النقل بنجاح" : "تم النسخ بنجاح"); refresh(); }); }
            catch (Exception e) { activity.runOnUiThread(() -> toast("فشل اللصق: " + e.getMessage())); }
        });
    }

    private String toLinuxPath(File f) {
        File sd = Environment.getExternalStorageDirectory();
        return FileManagerPolicy.toLinuxPath(f.getAbsolutePath(), LinuxPaths.getRootfsDir(activity).getAbsolutePath(), sd != null ? sd.getAbsolutePath() : "/storage/emulated/0", FileRootsProvider.getFirstRemovablePath(activity));
    }
    private void toast(String msg) { Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show(); }
    public void destroy() { io.shutdownNow(); }
}
