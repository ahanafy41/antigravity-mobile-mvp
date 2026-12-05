package com.ahmed.agyhub.mobile.files;

import com.ahmed.agyhub.mobile.core.FileManagerPolicy;
import java.io.*;
import java.nio.file.Files;
import java.util.*;

/** Symlink-safe directory listing, create, rename, delete, copy, and move operations. */
public final class FileOpsEngine {

    private FileOpsEngine() {}

    public static List<File> listDirectory(File dir, boolean showHidden, String filter) {
        List<File> dirs = new ArrayList<>(), files = new ArrayList<>();
        File[] children = dir != null ? dir.listFiles() : null;
        if (children == null) return dirs;
        String q = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        for (File f : children) {
            String name = f.getName();
            if (!showHidden && name.startsWith(".")) continue;
            if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q)) continue;
            if (f.isDirectory()) dirs.add(f); else files.add(f);
        }
        Collections.sort(dirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        Collections.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        dirs.addAll(files);
        return dirs;
    }

    public static boolean createDir(File parent, String name) {
        return parent != null && FileManagerPolicy.isValidEntryName(name) && new File(parent, name.trim()).mkdir();
    }

    public static boolean createEmptyFile(File parent, String name) throws IOException {
        return parent != null && FileManagerPolicy.isValidEntryName(name) && new File(parent, name.trim()).createNewFile();
    }

    public static boolean rename(File target, String newName) {
        if (target == null || !FileManagerPolicy.isValidEntryName(newName)) return false;
        File dst = new File(target.getParentFile(), newName.trim());
        return !dst.exists() && target.renameTo(dst);
    }

    public static boolean deleteSafely(File target) {
        if (target == null || !target.exists()) return false;
        if (Files.isSymbolicLink(target.toPath())) return target.delete();
        if (target.isDirectory()) {
            File[] children = target.listFiles();
            if (children != null) for (File c : children) deleteSafely(c);
        }
        return target.delete();
    }

    public static void copyOrMove(File src, File dstDir, boolean move) throws IOException {
        if (src == null || dstDir == null || !src.exists() || !dstDir.isDirectory()) throw new IOException("مسار غير صالح");
        File dst = new File(dstDir, src.getName());
        if (dst.exists()) throw new IOException("يوجد ملف أو مجلد بنفس الاسم هنا بالفعل");
        String srcCan = src.getCanonicalPath(), dstCan = dstDir.getCanonicalPath();
        if (src.isDirectory() && (dstCan.equals(srcCan) || dstCan.startsWith(srcCan + File.separator))) {
            throw new IOException("لا يمكن نسخ المجلد داخل نفسه");
        }
        if (move && src.renameTo(dst)) return;
        copyRecursive(src, dst);
        if (move) deleteSafely(src);
    }

    private static void copyRecursive(File src, File dst) throws IOException {
        if (Files.isSymbolicLink(src.toPath())) return;
        if (src.isDirectory()) {
            if (!dst.mkdirs() && !dst.isDirectory()) throw new IOException("فشل إنشاء المجلد: " + dst.getName());
            File[] children = src.listFiles();
            if (children != null) for (File c : children) copyRecursive(c, new File(dst, c.getName()));
            return;
        }
        try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
    }
}
