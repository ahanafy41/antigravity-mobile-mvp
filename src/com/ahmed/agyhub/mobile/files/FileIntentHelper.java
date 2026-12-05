package com.ahmed.agyhub.mobile.files;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import com.ahmed.agyhub.mobile.bridge.LocalFilePathGuard;
import com.ahmed.agyhub.mobile.bridge.LocalFileProvider;
import com.ahmed.agyhub.mobile.core.BridgePolicy;

import java.io.*;

/** Opens/shares local files via LocalFileProvider (content://) and opens All-Files permission. */
public final class FileIntentHelper {

    private FileIntentHelper() {}

    public static void openWithExternalApp(Context ctx, File file) {
        try {
            Uri uri = toShareableContentUri(ctx, file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, LocalFilePathGuard.guessMimeType(file.getName()));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(Intent.createChooser(intent, "فتح باستخدام"));
        } catch (Exception e) { Toast.makeText(ctx, "تعذر فتح الملف: " + e.getMessage(), Toast.LENGTH_SHORT).show(); }
    }

    public static void shareFile(Context ctx, File file) {
        try {
            Uri uri = toShareableContentUri(ctx, file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(LocalFilePathGuard.guessMimeType(file.getName()));
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(Intent.createChooser(intent, "مشاركة الملف"));
        } catch (Exception e) { Toast.makeText(ctx, "تعذر مشاركة الملف: " + e.getMessage(), Toast.LENGTH_SHORT).show(); }
    }

    public static void openAllFilesPermission(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) {
            try { a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.getPackageName()))); }
            catch (Exception e) {
                try { a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
                catch (Exception ignored) { Toast.makeText(a, "تعذر فتح إعدادات صلاحية الملفات", Toast.LENGTH_SHORT).show(); }
            }
        }
    }

    private static Uri toShareableContentUri(Context ctx, File file) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("الملف غير موجود");
        String path = file.getCanonicalPath();
        if (BridgePolicy.isAllowedStorageFilePath(path)) return LocalFileProvider.fileToContentUri(new File(path));
        File extCache = ctx.getExternalCacheDir();
        if (extCache == null) throw new IOException("لا توجد ذاكرة مؤقتة للمشاركة");
        File shareDir = new File(extCache, "shared");
        if (!shareDir.exists()) shareDir.mkdirs();
        File staged = new File(shareDir, file.getName());
        try (FileInputStream in = new FileInputStream(file); FileOutputStream out = new FileOutputStream(staged)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
        return LocalFileProvider.fileToContentUri(staged.getCanonicalFile());
    }
}
