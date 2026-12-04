package com.ahmed.agyhub.mobile;

import com.ahmed.agyhub.mobile.core.TarPathUtils;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

/**
 * POSIX/GNU/PAX tar stream extractor delegating to TarPathUtils, TarStreamOps, and TarFsOps.
 */
public final class TarExtractor {

    public interface ProgressCallback {
        void onProgress(int filesExtracted, long bytesExtracted);
    }

    private TarExtractor() {}

    public static void extract(InputStream rawIn, File destDir, int stripComponents, ProgressCallback cb)
            throws IOException {
        BufferedInputStream in = new BufferedInputStream(rawIn, 65536);
        if (!destDir.exists() && !destDir.mkdirs()) throw new IOException("Cannot create rootfs dir: " + destDir);
        String canonDest = destDir.getCanonicalPath();
        byte[] header = new byte[512], copyBuf = new byte[32768];
        String gnuLongName = null, gnuLongLink = null;
        Map<String, String> pax = null;
        int files = 0;
        long bytes = 0, lastReport = 0;

        while (true) {
            int n = TarStreamOps.readFully(in, header, 0, 512);
            if (n < 512 || TarPathUtils.isZeroBlock(header)) break;
            String name = TarPathUtils.parseString(header, 0, 100);
            String prefix = TarPathUtils.parseString(header, 345, 155);
            if (!prefix.isEmpty()) name = prefix + "/" + name;
            int mode = (int) TarPathUtils.parseOctal(header, 100, 8);
            long size = TarPathUtils.parseOctal(header, 124, 12);
            byte type = header[156];
            String link = TarPathUtils.parseString(header, 157, 100);

            if (type == 'L') { gnuLongName = TarStreamOps.readMetaString(in, size); TarStreamOps.skipPadding(in, size); continue; }
            if (type == 'K') { gnuLongLink = TarStreamOps.readMetaString(in, size); TarStreamOps.skipPadding(in, size); continue; }
            if (type == 'x' || type == 'g') {
                byte[] meta = TarStreamOps.readMetaBytes(in, size);
                TarStreamOps.skipPadding(in, size);
                if (type == 'x') pax = TarPathUtils.parsePax(meta);
                continue;
            }
            if (gnuLongName != null) { name = gnuLongName; gnuLongName = null; }
            if (gnuLongLink != null) { link = gnuLongLink; gnuLongLink = null; }
            if (pax != null) {
                if (pax.containsKey("path")) name = pax.get("path");
                if (pax.containsKey("linkpath")) link = pax.get("linkpath");
                if (pax.containsKey("size")) try { size = Long.parseLong(pax.get("size")); } catch (NumberFormatException ignored) {}
                pax = null;
            }

            String rel = TarPathUtils.stripPath(name, stripComponents);
            if (rel == null || rel.isEmpty() || type == '3' || type == '4' || type == '6') {
                TarStreamOps.skipDataAndPadding(in, size);
                continue;
            }
            File out = new File(destDir, rel);
            String parent = out.getParentFile() != null ? out.getParentFile().getCanonicalPath() : canonDest;
            if (!parent.equals(canonDest) && !parent.startsWith(canonDest + File.separator)) {
                TarStreamOps.skipDataAndPadding(in, size);
                continue;
            }
            bytes += TarFsOps.writeEntry(in, destDir, out, rel, type, mode, size, link, stripComponents, copyBuf);
            files++;
            if (cb != null && (files % 250 == 0 || bytes - lastReport >= 4 * 1024 * 1024)) {
                lastReport = bytes;
                cb.onProgress(files, bytes);
            }
        }
        if (cb != null) cb.onProgress(files, bytes);
    }
}
