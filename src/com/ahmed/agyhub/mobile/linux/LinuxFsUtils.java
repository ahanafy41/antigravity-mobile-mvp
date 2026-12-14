package com.ahmed.agyhub.mobile.linux;

import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.core.SetupProgressFormatter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Filesystem size, recursive delete, symlink check, and Debian tarball downloader.
 */
public final class LinuxFsUtils {

    private LinuxFsUtils() {}

    public static long getDiskUsageMb(File dir) {
        if (dir == null || !dir.exists()) return 0;
        return dirSizeBytes(dir) / (1024 * 1024);
    }

    private static long dirSizeBytes(File f) {
        if (f == null || !f.exists()) return 0;
        try { if (isSymlink(f)) return 0; } catch (IOException ignored) { return 0; }
        if (f.isFile()) return f.length();
        long sum = 0;
        File[] children = f.listFiles();
        if (children != null) for (File c : children) sum += dirSizeBytes(c);
        return sum;
    }

    public static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        try {
            if (!isSymlink(f) && f.isDirectory()) {
                File[] children = f.listFiles();
                if (children != null) for (File c : children) deleteRecursive(c);
            }
        } catch (IOException ignored) {}
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static boolean isSymlink(File f) throws IOException {
        File canonParent = f.getParentFile() == null ? null : f.getParentFile().getCanonicalFile();
        File fileInCanon = canonParent == null ? f : new File(canonParent, f.getName());
        return !fileInCanon.getCanonicalFile().equals(fileInCanon.getAbsoluteFile());
    }

    public static void downloadWithProgress(String urlStr, File dest, LinuxEnv.ProgressListener listener)
            throws IOException {
        String currentUrl = urlStr;
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) new URL(currentUrl).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "Antigravity/0.7.18");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new IOException("Redirect without Location");
                currentUrl = loc;
                continue;
            }
            if (code != 200) { conn.disconnect(); throw new IOException("فشل التحميل برمز HTTP: " + code); }
            break;
        }
        if (conn == null) throw new IOException("تعذر فتح الاتصال.");

        long total = conn.getContentLengthLong();
        try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(dest)) {
            byte[] buf = new byte[32768];
            long downloaded = 0;
            int lastBucket = 0, n;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n);
                downloaded += n;
                if (total > 0 && listener != null) {
                    int bucket = SetupProgressFormatter.downloadBucket((int) ((downloaded * 100) / total));
                    if (bucket > lastBucket) {
                        lastBucket = bucket;
                        int overall = SetupProgressFormatter.overallDownloadPercent(bucket);
                        listener.onProgress(overall, "الخطوة 1 من 4: تم تحميل " + bucket + "% من نواة النظام.", true);
                    }
                }
            }
        } finally {
            conn.disconnect();
        }
    }
}
