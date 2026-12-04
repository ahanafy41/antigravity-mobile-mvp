package com.ahmed.agyhub.mobile;

import android.system.ErrnoException;
import android.system.Os;

import com.ahmed.agyhub.mobile.core.TarPathUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Filesystem entry creation helpers for TAR extraction (dirs, symlinks, hardlinks, regular files).
 */
final class TarFsOps {

    private TarFsOps() {}

    static long writeEntry(InputStream in, File destDir, File outFile, String relPath,
                           byte typeFlag, int mode, long size, String linkName,
                           int stripComponents, byte[] copyBuf) throws IOException {
        if (typeFlag == '5') {
            if (!outFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outFile.mkdirs();
            }
            safeChmod(outFile, mode | 0700);
            TarStreamOps.skipDataAndPadding(in, size);
            return 0L;
        }
        if (typeFlag == '2') {
            ensureParent(outFile);
            deleteIfExists(outFile);
            try { Os.symlink(linkName, outFile.getAbsolutePath()); } catch (ErrnoException ignored) {}
            TarStreamOps.skipDataAndPadding(in, size);
            return 0L;
        }
        if (typeFlag == '1') {
            ensureParent(outFile);
            deleteIfExists(outFile);
            String stripped = TarPathUtils.stripPath(linkName, stripComponents);
            if (stripped != null && !stripped.isEmpty()) {
                File target = new File(destDir, stripped);
                try {
                    Os.link(target.getAbsolutePath(), outFile.getAbsolutePath());
                } catch (ErrnoException e) {
                    try { Os.symlink("/" + stripped, outFile.getAbsolutePath()); } catch (ErrnoException ignored) {}
                }
            }
            TarStreamOps.skipDataAndPadding(in, size);
            return 0L;
        }
        if (typeFlag == '0' || typeFlag == 0) {
            ensureParent(outFile);
            deleteIfExists(outFile);
            long rem = size;
            long written = 0L;
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                while (rem > 0) {
                    int r = in.read(copyBuf, 0, (int) Math.min(copyBuf.length, rem));
                    if (r < 0) throw new IOException("Unexpected EOF in tar entry: " + relPath);
                    fos.write(copyBuf, 0, r);
                    rem -= r;
                    written += r;
                }
            }
            TarStreamOps.skipPadding(in, size);
            safeChmod(outFile, mode == 0 ? 0644 : (mode | 0600));
            return written;
        }
        TarStreamOps.skipDataAndPadding(in, size);
        return 0L;
    }

    private static void ensureParent(File f) {
        File p = f.getParentFile();
        if (p != null && !p.exists()) {
            //noinspection ResultOfMethodCallIgnored
            p.mkdirs();
        }
    }

    private static void deleteIfExists(File f) {
        try { Os.remove(f.getAbsolutePath()); } catch (ErrnoException ignored) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    private static void safeChmod(File f, int mode) {
        try { Os.chmod(f.getAbsolutePath(), mode & 07777); } catch (ErrnoException ignored) {}
    }
}
