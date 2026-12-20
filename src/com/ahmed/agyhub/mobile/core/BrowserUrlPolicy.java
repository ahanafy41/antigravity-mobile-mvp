package com.ahmed.agyhub.mobile.core;

import java.util.Locale;

/**
 * Pure Java HTTP/HTTPS URL normalizer and validator for the built-in browser.
 */
public final class BrowserUrlPolicy {

    private BrowserUrlPolicy() {}

    public static String normalizeHttpUrl(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty() || hasControlChars(s)) return null;
        String lower = s.toLowerCase(Locale.US);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return hasValidHost(s) ? s : null;
        }
        int colon = s.indexOf(':');
        int slash = s.indexOf('/');
        if (colon > 0 && (slash < 0 || colon < slash)) {
            String before = lower.substring(0, colon);
            if (!isHostWithPort(before, s, colon)) return null;
        }
        if (s.indexOf(' ') >= 0) return null;
        String full = (shouldDefaultToHttp(s) ? "http://" : "https://") + s;
        return hasValidHost(full) ? full : null;
    }

    private static boolean shouldDefaultToHttp(String rawWithoutScheme) {
        String host = BrowserLocalNetworkPolicy.extractNormalizedHost(rawWithoutScheme);
        return BrowserLocalNetworkPolicy.isPrivateLanHost(host);
    }

    private static boolean hasControlChars(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20 || c == 0x7f) return true;
        }
        return false;
    }

    private static boolean isLoopbackPrefix(String lower) {
        return lower.startsWith("localhost") || lower.startsWith("127.0.0.1");
    }

    private static boolean isHostWithPort(String host, String full, int colon) {
        if (!isLoopbackPrefix(host) && !host.contains(".")) return false;
        int end = full.indexOf('/', colon);
        String portStr = end < 0 ? full.substring(colon + 1) : full.substring(colon + 1, end);
        if (portStr.isEmpty()) return false;
        for (int i = 0; i < portStr.length(); i++) {
            if (!Character.isDigit(portStr.charAt(i))) return false;
        }
        return true;
    }

    private static boolean hasValidHost(String url) {
        int idx = url.indexOf("://");
        if (idx < 0) return false;
        String rest = url.substring(idx + 3);
        int end = rest.indexOf('/');
        String authority = end < 0 ? rest : rest.substring(0, end);
        if (authority.isEmpty() || authority.indexOf(' ') >= 0) return false;
        int colon = authority.indexOf(':');
        String host = colon < 0 ? authority : authority.substring(0, colon);
        return !host.isEmpty() && (host.contains(".") || "localhost".equalsIgnoreCase(host));
    }
}
