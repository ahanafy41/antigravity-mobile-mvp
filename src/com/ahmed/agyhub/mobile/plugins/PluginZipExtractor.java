package com.ahmed.agyhub.mobile.plugins;

import android.system.ErrnoException;
import android.system.Os;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Zip-slip-safe extractor and executable permission setter for plugin archives.
 */
final class PluginZipExtractor {

    private PluginZipExtractor() {}

    static void extractZip(File zipFile, File targetDir) throws IOException {
        deleteRecursive(targetDir);
        if (!targetDir.mkdirs()) {
            throw new IOException("تعذر إنشاء مجلد الإضافة: " + targetDir.getAbsolutePath());
        }
        String canonBase = targetDir.getCanonicalPath() + File.separator;
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry ze;
            byte[] buf = new byte[8192];
            while ((ze = zis.getNextEntry()) != null) {
                String name = ze.getName();
                if (name.contains("..")) continue;
                File out = new File(targetDir, name);
                if (!out.getCanonicalPath().startsWith(canonBase)
                        && !out.getCanonicalPath().equals(targetDir.getCanonicalPath())) {
                    continue;
                }
                if (ze.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    out.mkdirs();
                } else {
                    if (out.getParentFile() != null) {
                        //noinspection ResultOfMethodCallIgnored
                        out.getParentFile().mkdirs();
                    }
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buf)) != -1) fos.write(buf, 0, n);
                    }
                    if (name.contains("/bin/") || name.endsWith(".sh")) {
                        try { Os.chmod(out.getAbsolutePath(), 0755); } catch (ErrnoException ignored) {}
                    }
                }
                zis.closeEntry();
            }
        }
    }

    static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
