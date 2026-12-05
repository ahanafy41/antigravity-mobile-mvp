package com.ahmed.agyhub.mobile.files;

import android.content.Context;
import android.os.Environment;

import com.ahmed.agyhub.mobile.linux.LinuxPaths;
import com.ahmed.agyhub.mobile.linux.RemovableStorageFinder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Discovers all browsable storage roots: Linux workspace, Debian rootfs, .gemini,
 * Android internal storage (/sdcard), and any removable SD cards / USB OTG drives.
 */
public final class FileRootsProvider {

    public static final class FileRoot {
        public final String label;
        public final File dir;
        public final boolean requiresAllFilesPerm;

        public FileRoot(String label, File dir, boolean requiresAllFilesPerm) {
            this.label = label;
            this.dir = dir;
            this.requiresAllFilesPerm = requiresAllFilesPerm;
        }
    }

    private FileRootsProvider() {}

    public static List<FileRoot> getRoots(Context ctx) {
        List<FileRoot> roots = new ArrayList<>();
        File rootfs = LinuxPaths.getRootfsDir(ctx);
        File linuxHome = new File(rootfs, "root");
        if (linuxHome.exists() && linuxHome.isDirectory()) {
            roots.add(new FileRoot("مشاريع لينكس (/root)", linuxHome, false));
        } else {
            roots.add(new FileRoot("ملفات التطبيق الداخلية", ctx.getFilesDir(), false));
        }
        if (rootfs.exists() && rootfs.isDirectory()) {
            roots.add(new FileRoot("بيئة Debian الكاملة (/)", rootfs, false));
        }
        File gemini = LinuxPaths.getPersistentGeminiDir(ctx);
        if (gemini.exists()) {
            roots.add(new FileRoot("إعدادات ومهارات Gemini (.gemini)", gemini, false));
        }
        File primary = Environment.getExternalStorageDirectory();
        if (primary != null) {
            roots.add(new FileRoot("الذاكرة الداخلية (/sdcard)", primary, true));
        }
        List<File> removables = RemovableStorageFinder.getRemovableStorageDirs(ctx);
        for (int i = 0; i < removables.size(); i++) {
            File rem = removables.get(i);
            String name = rem.getName();
            String label = "كارت الميموري (" + (name == null || name.isEmpty() ? ("#" + (i + 1)) : name) + ")";
            roots.add(new FileRoot(label, rem, true));
        }
        return roots;
    }

    public static String getFirstRemovablePath(Context ctx) {
        List<File> rem = RemovableStorageFinder.getRemovableStorageDirs(ctx);
        return rem.isEmpty() ? null : rem.get(0).getAbsolutePath();
    }
}
