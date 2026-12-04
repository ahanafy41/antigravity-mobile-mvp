package com.ahmed.agyhub.mobile.bridge;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

public final class LocalFileProvider extends ContentProvider {

    public static final String AUTHORITY = "com.ahmed.agyhub.mobile.files";

    public static Uri fileToContentUri(File file) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).path(file.getAbsolutePath()).build();
    }

    public static String guessMimeType(String name) {
        return LocalFilePathGuard.guessMimeType(name);
    }

    @Override
    public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && !"r".equals(mode)) throw new SecurityException("Read-only provider");
        return ParcelFileDescriptor.open(
                LocalFilePathGuard.resolveValidatedFile(uri, AUTHORITY),
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return LocalFilePathGuard.guessMimeType(uri != null ? uri.getPath() : null);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File file;
        try {
            file = LocalFilePathGuard.resolveValidatedFile(uri, AUTHORITY);
        } catch (Exception e) {
            return null;
        }
        String[] cols = (projection != null && projection.length > 0)
                ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = file.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = file.length();
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException("Read-only"); }

    @Override
    public int delete(Uri uri, String s, String[] sa) { throw new UnsupportedOperationException("Read-only"); }

    @Override
    public int update(Uri uri, ContentValues v, String s, String[] sa) { throw new UnsupportedOperationException("Read-only"); }
}
