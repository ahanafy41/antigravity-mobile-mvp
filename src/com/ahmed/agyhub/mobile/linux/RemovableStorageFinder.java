package com.ahmed.agyhub.mobile.linux;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class RemovableStorageFinder {
    private RemovableStorageFinder() {}

    public static List<File> getRemovableStorageDirs(Context ctx) {
        Set<String> seen = new LinkedHashSet<>();
        List<File> result = new ArrayList<>();
        File primary = Environment.getExternalStorageDirectory();
        String primaryPath = primary != null ? primary.getAbsolutePath() : "/storage/emulated/0";
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                StorageManager sm = (StorageManager) ctx.getSystemService(Context.STORAGE_SERVICE);
                if (sm != null) {
                    for (StorageVolume vol : sm.getStorageVolumes()) {
                        if (vol == null || vol.isPrimary()) continue;
                        File d = vol.getDirectory();
                        if (d != null && d.exists() && !d.getAbsolutePath().equals(primaryPath) && seen.add(d.getAbsolutePath()))
                            result.add(d);
                    }
                }
            } catch (Exception ignored) {}
        }
        try {
            File[] extAppDirs = ctx.getExternalFilesDirs(null);
            if (extAppDirs != null) {
                for (File f : extAppDirs) {
                    if (f == null) continue;
                    String p = f.getAbsolutePath();
                    int idx = p.indexOf("/Android/data/");
                    if (idx > 0) {
                        String rootPath = p.substring(0, idx);
                        File d = new File(rootPath);
                        if (!rootPath.equals(primaryPath) && d.exists() && seen.add(d.getAbsolutePath())) result.add(d);
                    }
                }
            }
        } catch (Exception ignored) {}
        return result;
    }

    public static String testSdcardAccess(Context ctx) {
        StringBuilder sb = new StringBuilder();
        boolean perm = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
        sb.append("إذن كل الملفات: ").append(perm ? "ممنوح" : "غير ممنوح").append('\n');
        File sd = Environment.getExternalStorageDirectory();
        String[] javaList = (sd != null && sd.exists()) ? sd.list() : null;
        sb.append(javaList != null ? "قراءة أندرويد لـ " + sd.getAbsolutePath() + ": نجحت (" + javaList.length + " عنصر)\n" : "قراءة أندرويد لـ /sdcard: فشلت\n");
        List<File> remDirs = getRemovableStorageDirs(ctx);
        if (remDirs.isEmpty()) sb.append("كارت الميموري الخارجي: لم يتم اكتشاف كارت خارجي.\n");
        else for (File rem : remDirs) {
            String[] rList = rem.list();
            sb.append("كارت الميموري (").append(rem.getAbsolutePath()).append("): ").append(rList != null ? ("مقروء (" + rList.length + " عنصر)") : "غير مقروء").append('\n');
        }
        if (LinuxPaths.isInstalled(ctx)) {
            StringBuilder out = new StringBuilder();
            try {
                int code = ProotProcessFactory.runCommandBlocking(ctx,
                        "cnt=$(ls -A /sdcard 2>&1 | wc -l); if touch /sdcard/.agy_rw 2>/dev/null; then rm -f /sdcard/.agy_rw; s=RW; else s=RO; fi; echo \"SDCARD=$cnt($s)\"; "
                                + "if [ -d /ext_sd ]; then ec=$(ls -A /ext_sd 2>&1 | wc -l); if touch /ext_sd/.agy_rw 2>/dev/null; then rm -f /ext_sd/.agy_rw; e=RW; else e=RO; fi; echo \"EXT_SD=$ec($e)\"; fi",
                        l -> { if (out.length() > 0) out.append(" | "); out.append(l); });
                sb.append("داخل Debian proot: كود ").append(code).append(" -> ").append(out.toString().trim());
            } catch (IOException e) { sb.append("داخل Debian proot: خطأ ").append(e.getMessage()); }
        } else sb.append("بيئة Debian غير مثبتة بعد.");
        return sb.toString();
    }
}
