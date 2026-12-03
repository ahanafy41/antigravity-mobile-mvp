package com.ahmed.agyhub.mobile.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java parser for assets/plugins_catalog.json (zero android.* dependencies).
 */
public final class PluginCatalogParser {

    public static final class PluginEntry {
        public final String id;
        public final String displayName;
        public final String version;
        public final String description;
        public final long sizeBytes;
        public final String downloadUrl;

        public PluginEntry(String id, String displayName, String version,
                           String description, long sizeBytes, String downloadUrl) {
            this.id = id;
            this.displayName = displayName;
            this.version = version;
            this.description = description;
            this.sizeBytes = sizeBytes;
            this.downloadUrl = downloadUrl;
        }
    }

    private static final Pattern ID_PAT = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern NAME_PAT = Pattern.compile("\"displayName\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern VER_PAT = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern DESC_PAT = Pattern.compile("\"description\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern URL_PAT = Pattern.compile("\"downloadUrl\"\\s*:\\s*\"(https://[^\"]+)\"");
    private static final Pattern SIZE_PAT = Pattern.compile("\"sizeBytes\"\\s*:\\s*(\\d+)");

    private PluginCatalogParser() {}

    public static List<PluginEntry> parseCatalog(String json) {
        List<PluginEntry> list = new ArrayList<>();
        if (json == null || json.isEmpty()) return list;

        int arrKey = json.indexOf("\"plugins\"");
        if (arrKey < 0) return list;
        int arrStart = json.indexOf('[', arrKey);
        if (arrStart < 0) return list;

        boolean inStr = false;
        boolean escaped = false;
        int depth = 0;
        int objStart = -1;

        for (int i = arrStart + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\' && inStr) {
                escaped = true;
                continue;
            }
            if (c == '"') {
                inStr = !inStr;
                continue;
            }
            if (inStr) continue;

            if (c == '{') {
                if (depth == 0) objStart = i;
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0 && objStart >= 0) {
                    PluginEntry e = parseEntry(json.substring(objStart, i + 1));
                    if (e != null) list.add(e);
                    objStart = -1;
                }
            } else if (c == ']' && depth == 0) {
                break;
            }
        }
        return list;
    }

    private static PluginEntry parseEntry(String obj) {
        String id = matchStr(ID_PAT, obj);
        String name = matchStr(NAME_PAT, obj);
        String url = matchStr(URL_PAT, obj);
        if (id == null || name == null || url == null) return null;

        String ver = matchStr(VER_PAT, obj);
        String desc = matchStr(DESC_PAT, obj);
        if (desc != null) desc = desc.replace("\\\"", "\"");
        long size = 0L;
        Matcher sm = SIZE_PAT.matcher(obj);
        if (sm.find()) {
            try {
                size = Long.parseLong(sm.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return new PluginEntry(id, name, ver != null ? ver : "1.0.0",
                desc != null ? desc : "", size, url);
    }

    private static String matchStr(Pattern p, String src) {
        Matcher m = p.matcher(src);
        return m.find() ? m.group(1) : null;
    }
}
