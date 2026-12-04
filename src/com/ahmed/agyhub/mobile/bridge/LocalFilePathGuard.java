package com.ahmed.agyhub.mobile.bridge;

import android.net.Uri;
import android.webkit.MimeTypeMap;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Locale;

public final class LocalFilePathGuard {

    private LocalFilePathGuard() {
    }

    public static String guessMimeType(String name) {
        if (name == null) return "application/octet-stream";
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) {
            String ext = name.substring(dot + 1).toLowerCase(Locale.US);
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime != null && !mime.isEmpty()) return mime;
        }
        return "application/octet-stream";
    }

    public static File resolveValidatedFile(Uri uri, String authority) throws FileNotFoundException {
        if (uri == null || !authority.equals(uri.getAuthority())) {
            throw new FileNotFoundException("Invalid authority");
        }
        String rawPath = uri.getPath();
        if (!BridgePolicy.isAllowedStorageFilePath(rawPath)) {
            throw new SecurityException("Path outside allowed storage roots");
        }
        File file = new File(rawPath);
        try {
            if (!BridgePolicy.isAllowedStorageFilePath(file.getCanonicalPath())) {
                throw new SecurityException("Canonical path outside allowed storage roots");
            }
        } catch (IOException e) {
            throw new FileNotFoundException("Cannot resolve canonical path");
        }
        if (!file.exists() || !file.isFile()) {
            throw new FileNotFoundException("File not found: " + rawPath);
        }
        return file;
    }
}
