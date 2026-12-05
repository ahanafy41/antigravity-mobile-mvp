package com.ahmed.agyhub.mobile.files;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** UTF-8 text reading (bounded) and writing helpers for the File Manager. */
public final class FileTextIo {

    private FileTextIo() {}

    public static byte[] readSampleBytes(File file, int maxBytes) throws IOException {
        try (FileInputStream in = new FileInputStream(file); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int total = 0, n;
            while (total < maxBytes && (n = in.read(buf, 0, Math.min(buf.length, maxBytes - total))) != -1) {
                bos.write(buf, 0, n);
                total += n;
            }
            return bos.toByteArray();
        }
    }

    public static void writeTextUtf8(File file, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
        }
    }
}
