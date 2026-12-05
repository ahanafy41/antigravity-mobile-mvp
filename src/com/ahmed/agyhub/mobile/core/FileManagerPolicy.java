package com.ahmed.agyhub.mobile.core;

import java.util.*;

/** Pure-Java policies for the built-in accessible file manager (zero android.* deps). */
public final class FileManagerPolicy {
    public static final int MAX_TEXT_PREVIEW_BYTES = 256 * 1024;
    private static final Set<String> TEXT_EXTS = new HashSet<>(Arrays.asList(
            "txt", "md", "json", "xml", "yaml", "yml", "toml", "ini", "cfg", "conf", "env",
            "properties", "gradle", "sh", "bash", "zsh", "py", "java", "kt", "js", "ts",
            "jsx", "tsx", "html", "htm", "css", "scss", "c", "h", "cpp", "hpp", "rs", "go",
            "lua", "sql", "csv", "log", "gitignore", "dockerfile", "makefile", "mk"));

    private FileManagerPolicy() {}

    public static boolean isValidEntryName(String name) {
        if (name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty() || ".".equals(trimmed) || "..".equals(trimmed)) return false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '/' || c == '\\' || c == '\0' || c < 0x20) return false;
        }
        return true;
    }

    public static String toLinuxPath(String androidPath, String rootfsPath, String primarySdPath, String extSdPath) {
        if (androidPath == null || androidPath.isEmpty()) return "/";
        String p = stripSlash(androidPath);
        String mapped = mapPrefix(p, rootfsPath, "");
        if (mapped != null) return mapped.isEmpty() ? "/" : mapped;
        mapped = mapPrefix(p, primarySdPath, "/sdcard");
        if (mapped != null) return mapped;
        mapped = mapPrefix(p, extSdPath, "/ext_sd");
        return mapped != null ? mapped : p;
    }

    private static String mapPrefix(String path, String root, String targetPrefix) {
        if (root == null || root.isEmpty()) return null;
        String r = stripSlash(root);
        if (path.equals(r)) return targetPrefix;
        if (path.startsWith(r + "/")) return targetPrefix + path.substring(r.length());
        return null;
    }

    public static String formatSizeArabic(long bytes) {
        if (bytes < 0) return "0 بايت";
        if (bytes < 1024) return bytes + " بايت";
        double kb = bytes / 1024.0;
        if (kb < 1024.0) return String.format(Locale.US, "%.1f كيلوبايت", kb);
        double mb = kb / 1024.0;
        if (mb < 1024.0) return String.format(Locale.US, "%.1f ميجابايت", mb);
        return String.format(Locale.US, "%.2f جيجابايت", mb / 1024.0);
    }

    public static boolean isLikelyTextFile(String fileName, byte[] sample) {
        if (fileName != null) {
            String lower = fileName.toLowerCase(Locale.US);
            int dot = lower.lastIndexOf('.');
            if (dot >= 0 && dot < lower.length() - 1 && TEXT_EXTS.contains(lower.substring(dot + 1))) return true;
            if (lower.startsWith(".") && dot == 0) return true;
        }
        if (sample == null || sample.length == 0) return true;
        int bad = 0;
        for (byte b : sample) {
            int u = b & 0xFF;
            if (u == 0) return false;
            if (u < 0x09 || (u > 0x0D && u < 0x20)) bad++;
        }
        return bad * 10 <= sample.length;
    }

    public static List<String> splitLines(String content) {
        List<String> out = new ArrayList<>();
        if (content == null || content.isEmpty()) { out.add(""); return out; }
        String norm = content.replace("\r\n", "\n").replace('\r', '\n');
        int start = 0;
        for (int i = 0; i < norm.length(); i++) {
            if (norm.charAt(i) == '\n') { out.add(norm.substring(start, i)); start = i + 1; }
        }
        out.add(norm.substring(start));
        return out;
    }

    public static String joinLines(List<String> lines) {
        if (lines == null || lines.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines.get(i) == null ? "" : lines.get(i));
        }
        return sb.toString();
    }

    public static String formatLineLabel(int oneBasedIndex, String lineText) {
        return (lineText == null || lineText.isEmpty()) ? ("سطر " + oneBasedIndex + ": (سطر فارغ)") : ("سطر " + oneBasedIndex + ": " + lineText);
    }

    private static String stripSlash(String p) { while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1); return p; }
}
