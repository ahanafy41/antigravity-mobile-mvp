package com.ahmed.agyhub.mobile.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java parsers for official Google Antigravity Desktop Linux ARM64 downloads,
 * language_server startup ports, /auth/mint JSON tokens, and CPU dotprod capability.
 */
public final class DesktopReleaseParser {

    public static final class DesktopRelease {
        public final String version;
        public final String downloadUrl;
        public DesktopRelease(String version, String downloadUrl) {
            this.version = version;
            this.downloadUrl = downloadUrl;
        }
    }

    public static final class PortMatch {
        public final int port;
        public final boolean https;
        public PortMatch(int port, boolean https) {
            this.port = port;
            this.https = https;
        }
    }

    private static final Pattern TARBALL_PAT = Pattern.compile(
            "https://storage\\.googleapis\\.com/antigravity-public/antigravity-hub/([0-9]+\\.[0-9]+\\.[0-9]+)[^\"'\\s<>]*/linux-arm/Antigravity\\.tar\\.gz");
    private static final Pattern PORT_PAT = Pattern.compile(
            "listening on \\w+ port at (\\d+) for HTTP(S)?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern BOOTSTRAP_PAT = Pattern.compile(
            "\"bootstrapToken\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern OPEN_URL_PAT = Pattern.compile(
            "ANTIGRAVITY_OPEN_URL:\\s*(https?://\\S+)");

    private DesktopReleaseParser() {}

    public static DesktopRelease parseDownloadPage(String html) {
        if (html == null || html.isEmpty()) return null;
        Matcher m = TARBALL_PAT.matcher(html);
        if (!m.find()) return null;
        return new DesktopRelease(m.group(1), m.group(0));
    }

    public static PortMatch parseListenPort(String line) {
        if (line == null || line.isEmpty()) return null;
        Matcher m = PORT_PAT.matcher(line);
        if (!m.find()) return null;
        try {
            int p = Integer.parseInt(m.group(1));
            return (p > 0 && p <= 65535) ? new PortMatch(p, m.group(2) != null) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String parseBootstrapToken(String json) {
        if (json == null || json.isEmpty()) return null;
        Matcher m = BOOTSTRAP_PAT.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    public static String parseOpenUrlLine(String line) {
        if (line == null || line.isEmpty()) return null;
        Matcher m = OPEN_URL_PAT.matcher(line);
        return m.find() ? m.group(1) : null;
    }

    public static boolean cpuSupportsDotprod(String cpuinfo) {
        if (cpuinfo == null || cpuinfo.isEmpty()) return false;
        for (String line : cpuinfo.split("\n")) {
            String low = line.toLowerCase();
            if (!low.startsWith("features")) continue;
            for (String tok : low.split("[\\s:]+")) {
                if ("asimddp".equals(tok)) return true;
            }
        }
        return false;
    }
}
