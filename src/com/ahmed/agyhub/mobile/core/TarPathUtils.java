package com.ahmed.agyhub.mobile.core;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Pure Java TAR header and path-safety helpers (zero android.* dependencies).
 */
public final class TarPathUtils {

    private TarPathUtils() {}

    public static String stripPath(String path, int stripComponents) {
        if (path == null) return null;
        String clean = path;
        while (clean.startsWith("./")) clean = clean.substring(2);
        while (clean.startsWith("/")) clean = clean.substring(1);
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        if (clean.isEmpty()) return null;
        String[] parts = clean.split("/");
        if (parts.length <= stripComponents) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = stripComponents; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) return null;
            if (sb.length() > 0) sb.append('/');
            sb.append(part);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    public static boolean isZeroBlock(byte[] buf) {
        if (buf == null) return true;
        for (byte b : buf) {
            if (b != 0) return false;
        }
        return true;
    }

    public static String parseString(byte[] buf, int off, int len) {
        int end = off;
        int limit = off + len;
        while (end < limit && buf[end] != 0) end++;
        return new String(buf, off, end - off, StandardCharsets.UTF_8).trim();
    }

    public static long parseOctal(byte[] buf, int off, int len) {
        if ((buf[off] & 0x80) != 0) {
            long val = 0;
            for (int i = 1; i < len; i++) {
                val = (val << 8) | (buf[off + i] & 0xFFL);
            }
            return val;
        }
        long val = 0;
        int i = off;
        int limit = off + len;
        while (i < limit && (buf[i] == ' ' || buf[i] == 0)) i++;
        while (i < limit && buf[i] >= '0' && buf[i] <= '7') {
            val = (val << 3) + (buf[i] - '0');
            i++;
        }
        return val;
    }

    public static Map<String, String> parsePax(byte[] data) {
        Map<String, String> map = new HashMap<>();
        String text = new String(data, StandardCharsets.UTF_8);
        int pos = 0;
        while (pos < text.length()) {
            int sp = text.indexOf(' ', pos);
            if (sp < 0) break;
            int eq = text.indexOf('=', sp + 1);
            int nl = text.indexOf('\n', sp + 1);
            if (eq < 0 || nl < 0 || eq > nl) break;
            map.put(text.substring(sp + 1, eq), text.substring(eq + 1, nl));
            pos = nl + 1;
        }
        return map;
    }
}
