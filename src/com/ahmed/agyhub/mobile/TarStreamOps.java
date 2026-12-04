package com.ahmed.agyhub.mobile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Low-level TAR stream reading and 512-byte padding helpers.
 */
final class TarStreamOps {

    private TarStreamOps() {}

    static byte[] readMetaBytes(InputStream in, long size) throws IOException {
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

    static String readMetaString(InputStream in, long size) throws IOException {
        byte[] b = readMetaBytes(in, size);
        int end = b.length;
        while (end > 0 && (b[end - 1] == 0 || b[end - 1] == '\n')) end--;
        return new String(b, 0, end, StandardCharsets.UTF_8);
    }

    static int readFully(InputStream in, byte[] buf, int off, int len) throws IOException {
        int total = 0;
        while (total < len) {
            int r = in.read(buf, off + total, len - total);
            if (r < 0) return total;
            total += r;
        }
        return total;
    }

    static void skipPadding(InputStream in, long size) throws IOException {
        long mod = size % 512;
        if (mod != 0) skipFully(in, 512 - mod);
    }

    static void skipDataAndPadding(InputStream in, long size) throws IOException {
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
