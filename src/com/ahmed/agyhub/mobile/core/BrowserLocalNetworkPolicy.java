package com.ahmed.agyhub.mobile.core;

import java.util.Locale;

/**
 * Pure-JVM validator identifying private LAN and router hosts (RFC 1918 / loopback / .local).
 * Zero android.* or org.json.* imports.
 */
public final class BrowserLocalNetworkPolicy {

    private static final int IPV4_OCTET_COUNT = 4;
    private static final int MAX_OCTET = 255;

    private BrowserLocalNetworkPolicy() {}

    public static boolean isPrivateLanUrl(String url) {
        String host = extractNormalizedHost(url);
        return isPrivateLanHost(host);
    }

    public static boolean isPrivateLanHost(String rawHost) {
        if (rawHost == null) return false;
        String host = rawHost.trim().toLowerCase(Locale.US);
        if (host.isEmpty()) return false;
        if ("localhost".equals(host) || host.endsWith(".local")) return true;
        int[] octets = parseIpv4Octets(host);
        if (octets == null) return false;
        return isPrivateIpv4(octets[0], octets[1]);
    }

    public static String extractNormalizedHost(String rawUrl) {
        if (rawUrl == null) return "";
        String s = rawUrl.trim();
        if (s.isEmpty()) return "";
        int scheme = s.indexOf("://");
        if (scheme >= 0) s = s.substring(scheme + 3);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        int query = s.indexOf('?');
        if (query >= 0) s = s.substring(0, query);
        int at = s.lastIndexOf('@');
        if (at >= 0) s = s.substring(at + 1);
        int colon = s.indexOf(':');
        if (colon >= 0) s = s.substring(0, colon);
        return s.trim().toLowerCase(Locale.US);
    }

    private static boolean isPrivateIpv4(int a, int b) {
        if (a == 10 || a == 127) return true;
        if (a == 192 && b == 168) return true;
        if (a == 169 && b == 254) return true;
        return a == 172 && b >= 16 && b <= 31;
    }

    private static int[] parseIpv4Octets(String host) {
        String[] parts = host.split("\\.", -1);
        if (parts.length != IPV4_OCTET_COUNT) return null;
        int[] out = new int[IPV4_OCTET_COUNT];
        for (int i = 0; i < IPV4_OCTET_COUNT; i++) {
            int value = parseOctet(parts[i]);
            if (value < 0) return null;
            out[i] = value;
        }
        return out;
    }

    private static int parseOctet(String part) {
        if (part.isEmpty() || part.length() > 3) return -1;
        int val = 0;
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (c < '0' || c > '9') return -1;
            val = (val * 10) + (c - '0');
        }
        return val <= MAX_OCTET ? val : -1;
    }
}
