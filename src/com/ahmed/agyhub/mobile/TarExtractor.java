package com.ahmed.agyhub.mobile;

import android.system.ErrnoException;
import android.system.Os;

import com.ahmed.agyhub.mobile.core.TarPathUtils;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * POSIX/GNU/PAX tar stream extractor delegating path/header parsing to pure-Java TarPathUtils.
 */
public final class TarExtractor {

    public interface ProgressCallback {
        void onProgress(int filesExtracted, long bytesExtracted);
    }

    private TarExtractor() {}

    public static void extract(InputStream rawIn, File destDir, int stripComponents, ProgressCallback cb)
            throws IOException {
        BufferedInputStream in = new BufferedInputStream(rawIn, 65536);
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw new IOException("Cannot create rootfs dir: " + destDir);
        }
        String canonicalDest = destDir.getCanonicalPath();

        byte[] header = new byte[512];
        byte[] copyBuf = new byte[32768];
        String gnuLongName = null;
        String gnuLongLink = null;
        Map<String, String> paxHeaders = null;

        int filesCount = 0;
        long bytesTotal = 0;
        long lastReportBytes = 0;

        while (true) {
            int n = readFully(in, header, 0, 512);
            if (n < 512 || TarPathUtils.isZeroBlock(header)) break;

            String name = TarPathUtils.parseString(header, 0, 100);
            String prefix = TarPathUtils.parseString(header, 345, 155);
            if (!prefix.isEmpty()) name = prefix + "/" + name;
            int mode = (int) TarPathUtils.parseOctal(header, 100, 8);
            long size = TarPathUtils.parseOctal(header, 124, 12);
            byte typeFlag = header[156];
            String linkName = TarPathUtils.parseString(header, 157, 100);

            if (typeFlag == 'L') {
                gnuLongName = readMetaString(in, size);
                skipPadding(in, size);
                continue;
            }
            if (typeFlag == 'K') {
                gnuLongLink = readMetaString(in, size);
                skipPadding(in, size);
                continue;
            }
            if (typeFlag == 'x' || typeFlag == 'g') {
                byte[] meta = readMetaBytes(in, size);
                skipPadding(in, size);
                if (typeFlag == 'x') paxHeaders = TarPathUtils.parsePax(meta);
                continue;
            }

            if (gnuLongName != null) { name = gnuLongName; gnuLongName = null; }
            if (gnuLongLink != null) { linkName = gnuLongLink; gnuLongLink = null; }
            if (paxHeaders != null) {
                if (paxHeaders.containsKey("path")) name = paxHeaders.get("path");
                if (paxHeaders.containsKey("linkpath")) linkName = paxHeaders.get("linkpath");
                if (paxHeaders.containsKey("size")) {
                    try { size = Long.parseLong(paxHeaders.get("size")); } catch (NumberFormatException ignored) {}
                }
                paxHeaders = null;
            }

            String relPath = TarPathUtils.stripPath(name, stripComponents);
            if (relPath == null || relPath.isEmpty() || typeFlag == '3' || typeFlag == '4' || typeFlag == '6') {
                skipDataAndPadding(in, size);
                continue;
            }

            File outFile = new File(destDir, relPath);
            String targetParent = outFile.getParentFile() != null
                    ? outFile.getParentFile().getCanonicalPath() : canonicalDest;
            if (!targetParent.equals(canonicalDest)
                    && !targetParent.startsWith(canonicalDest + File.separator)) {
                skipDataAndPadding(in, size);
                continue;
            }

            if (typeFlag == '5') {
                if (!outFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    outFile.mkdirs();
                }
                safeChmod(outFile, mode | 0700);
                skipDataAndPadding(in, size);
            } else if (typeFlag == '2') {
                ensureParent(outFile);
                deleteIfExists(outFile);
                try { Os.symlink(linkName, outFile.getAbsolutePath()); } catch (ErrnoException ignored) {}
                skipDataAndPadding(in, size);
            } else if (typeFlag == '1') {
                ensureParent(outFile);
                deleteIfExists(outFile);
                String strippedLink = TarPathUtils.stripPath(linkName, stripComponents);
                if (strippedLink != null && !strippedLink.isEmpty()) {
                    File linkTarget = new File(destDir, strippedLink);
                    try {
                        Os.link(linkTarget.getAbsolutePath(), outFile.getAbsolutePath());
                    } catch (ErrnoException e) {
                        try { Os.symlink("/" + strippedLink, outFile.getAbsolutePath()); } catch (ErrnoException ignored) {}
                    }
                }
                skipDataAndPadding(in, size);
            } else if (typeFlag == '0' || typeFlag == 0) {
                ensureParent(outFile);
                deleteIfExists(outFile);
                long remaining = size;
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    while (remaining > 0) {
                        int r = in.read(copyBuf, 0, (int) Math.min(copyBuf.length, remaining));
                        if (r < 0) throw new IOException("Unexpected EOF in tar entry: " + relPath);
                        fos.write(copyBuf, 0, r);
                        remaining -= r;
                        bytesTotal += r;
                    }
                }
                skipPadding(in, size);
                safeChmod(outFile, mode == 0 ? 0644 : (mode | 0600));
            } else {
                skipDataAndPadding(in, size);
            }

            filesCount++;
            if (cb != null && (filesCount % 250 == 0 || bytesTotal - lastReportBytes >= 4 * 1024 * 1024)) {
                lastReportBytes = bytesTotal;
                cb.onProgress(filesCount, bytesTotal);
            }
        }
        if (cb != null) cb.onProgress(filesCount, bytesTotal);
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

    private static byte[] readMetaBytes(InputStream in, long size) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream((int) Math.min(size, 65536));
        byte[] buf = new byte[4096];
        long rem = size;
        while (rem > 0) {
            int r = in.read(buf, 0, (int) Math.min(buf.length, rem));
            if (r < 0) throw new IOException("Unexpected EOF in tar metadata");
            bos.write(buf, 0, r);
            rem -= r;
        }
        return bos.toByteArray();
    }

    private static String readMetaString(InputStream in, long size) throws IOException {
        byte[] b = readMetaBytes(in, size);
        int end = b.length;
        while (end > 0 && (b[end - 1] == 0 || b[end - 1] == '\n')) end--;
        return new String(b, 0, end, StandardCharsets.UTF_8);
    }

    private static int readFully(InputStream in, byte[] buf, int off, int len) throws IOException {
        int total = 0;
        while (total < len) {
            int r = in.read(buf, off + total, len - total);
            if (r < 0) return total;
            total += r;
        }
        return total;
    }

    private static void skipPadding(InputStream in, long size) throws IOException {
        long mod = size % 512;
        if (mod != 0) skipFully(in, 512 - mod);
    }

    private static void skipDataAndPadding(InputStream in, long size) throws IOException {
        if (size > 0) {
            skipFully(in, size);
            skipPadding(in, size);
        }
    }

    private static void skipFully(InputStream in, long n) throws IOException {
        long rem = n;
        byte[] buf = new byte[8192];
        while (rem > 0) {
            long skipped = in.skip(rem);
            if (skipped > 0) rem -= skipped;
            else {
                int r = in.read(buf, 0, (int) Math.min(buf.length, rem));
                if (r < 0) break;
                rem -= r;
            }
        }
    }
}
