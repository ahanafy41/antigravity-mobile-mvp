package com.ahmed.agyhub.mobile.core;

/**
 * Pure Java string escaper and WebView evaluateJavascript result unquoter.
 */
public final class BrowserJsCodec {

    private BrowserJsCodec() {}

    public static String escapeJsString(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\'': sb.append("\\'"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\u2028': sb.append("\\u2028"); break;
                case '\u2029': sb.append("\\u2029"); break;
                default: sb.append(c); break;
            }
        }
        return sb.toString();
    }

    public static String unquoteEvalResult(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if ("null".equals(s) || "undefined".equals(s)) return "";
        if (s.length() < 2 || s.charAt(0) != '"' || s.charAt(s.length() - 1) != '"') return s;
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 1; i < s.length() - 1; i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length() - 1) {
                char n = s.charAt(++i);
                if (n == 'n') out.append('\n');
                else if (n == 'r') out.append('\r');
                else if (n == 't') out.append('\t');
                else if (n == '"' || n == '\\' || n == '/') out.append(n);
                else if (n == 'u' && i + 4 < s.length() - 1) {
                    try {
                        out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                        i += 4;
                    } catch (NumberFormatException e) { out.append("\\u"); }
                } else out.append(n);
            } else out.append(c);
        }
        return out.toString();
    }
}
