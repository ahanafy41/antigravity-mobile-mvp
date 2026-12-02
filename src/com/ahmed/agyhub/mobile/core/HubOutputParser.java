package com.ahmed.agyhub.mobile.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java parser for Antigravity Hub stdout lines (token URL and Google OAuth links).
 */
public final class HubOutputParser {

    public static final class HubUrlMatch {
        public final int port;
        public final String normalizedUrl;

        public HubUrlMatch(int port, String normalizedUrl) {
            this.port = port;
            this.normalizedUrl = normalizedUrl;
        }
    }

    private static final Pattern GOOGLE_AUTH_PATTERN =
            Pattern.compile("https://accounts\\.google\\.com/[^\\s\"'<>)]+");
    private static final Pattern HUB_TOKEN_URL_PATTERN =
            Pattern.compile("http://(?:localhost|127\\.0\\.0\\.1):(\\d+)/#t=[a-fA-F0-9]+");

    private HubOutputParser() {}

    public static HubUrlMatch parseHubTokenUrl(String line) {
        if (line == null || line.isEmpty()) return null;
        Matcher m = HUB_TOKEN_URL_PATTERN.matcher(line);
        if (!m.find()) return null;
        String raw = m.group();
        String normalized = raw.replace("http://localhost:", "http://127.0.0.1:");
        int port = -1;
        try {
            port = Integer.parseInt(m.group(1));
        } catch (NumberFormatException ignored) {
        }
        return new HubUrlMatch(port, normalized);
    }

    public static String parseGoogleAuthUrl(String line) {
        if (line == null || line.isEmpty()) return null;
        Matcher m = GOOGLE_AUTH_PATTERN.matcher(line);
        return m.find() ? m.group() : null;
    }
}
