package com.ahmed.agyhub.mobile.update;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/**
 * Path-safety validation for UpdateApkProvider (<cacheDir>/updates/*.apk only).
 */
final class UpdateApkPathGuard {

    private UpdateApkPathGuard() {}

    static File getUpdatesDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "updates");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    static File resolveApk(Context ctx, Uri uri) throws FileNotFoundException {
        if (ctx == null || uri == null || !UpdateApkProvider.AUTHORITY.equals(uri.getAuthority())) {
            throw new FileNotFoundException("Invalid update URI");
        }
        String name = uri.getLastPathSegment();
        if (name == null || name.isEmpty() || name.contains("..")
                || name.contains("/") || !name.endsWith(".apk")) {
            throw new SecurityException("Invalid update APK name");
        }
        File updatesDir = getUpdatesDir(ctx);
        File file = new File(updatesDir, name);
        try {
            String dirCanon = updatesDir.getCanonicalPath();
            String fileCanon = file.getCanonicalPath();
            if (!fileCanon.startsWith(dirCanon + File.separator)) {
                throw new SecurityException("Path escape blocked");
            }
        } catch (IOException e) {
            throw new FileNotFoundException("Cannot resolve update APK path");
        }
        if (!file.exists() || !file.isFile()) {
            throw new FileNotFoundException("Update APK not found: " + name);
        }
        return file;
    }
}
