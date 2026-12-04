package com.ahmed.agyhub.mobile.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Java brace-balanced JSON array-of-objects splitter (zero external dependencies).
 */
public final class JsonArraySplitter {

    private JsonArraySplitter() {}

    public static List<String> extractObjects(String json, String arrayKey) {
        List<String> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        int keyIdx = json.indexOf("\"" + arrayKey + "\"");
        if (keyIdx < 0) return out;
        int arrStart = json.indexOf('[', keyIdx);
        if (arrStart < 0) return out;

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
                    out.add(json.substring(objStart, i + 1));
                    objStart = -1;
                }
            } else if (c == ']' && depth == 0) {
                break;
            }
        }
        return out;
    }
}
