package com.ahmed.agyhub.mobile.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java GitHub Releases parser and semantic version comparator (zero android.* dependencies).
 */
public final class AppUpdateChecker {

    public static final class ReleaseInfo {
        public final String version;
        public final String tagName;
        public final String apkDownloadUrl;
        public final String assetApiUrl;
        public final String apkName;
        public final long apkSizeBytes;
        public final String releaseNotes;

        public ReleaseInfo(String version, String tagName, String apkDownloadUrl,
                           String assetApiUrl, String apkName, long apkSizeBytes, String releaseNotes) {
            this.version = version;
            this.tagName = tagName;
            this.apkDownloadUrl = apkDownloadUrl;
            this.assetApiUrl = assetApiUrl;
            this.apkName = apkName;
            this.apkSizeBytes = apkSizeBytes;
            this.releaseNotes = releaseNotes;
        }
    }

    private static final Pattern TAG_PATTERN =
            Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern BODY_PATTERN =
            Pattern.compile("\"body\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern ASSET_BLOCK_PATTERN =
            Pattern.compile("\\{[^{}]*\"name\"\\s*:\\s*\"([^\"]+\\.apk)\"[^{}]*\\}");
    private static final Pattern ASSET_URL_PATTERN =
            Pattern.compile("\"url\"\\s*:\\s*\"(https://api\\.github\\.com/repos/[^\"]+/releases/assets/\\d+)\"");
    private static final Pattern BROWSER_URL_PATTERN =
            Pattern.compile("\"browser_download_url\"\\s*:\\s*\"(https://[^\"]+\\.apk)\"");
    private static final Pattern SIZE_PATTERN =
            Pattern.compile("\"size\"\\s*:\\s*(\\d+)");

    private AppUpdateChecker() {}

    public static String normalizeVersion(String raw) {
        if (raw == null) return "0.0.0";
        String s = raw.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1);
        }
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        return s.trim();
    }

    public static int compareVersions(String a, String b) {
        String[] pa = normalizeVersion(a).split("\\.");
        String[] pb = normalizeVersion(b).split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    public static boolean isNewerVersion(String candidate, String current) {
        return compareVersions(candidate, current) > 0;
    }

    public static ReleaseInfo parseGitHubReleaseJson(String json) {
        if (json == null || json.isEmpty()) return null;
        Matcher tagM = TAG_PATTERN.matcher(json);
        if (!tagM.find()) return null;
        String tagName = tagM.group(1);
        String version = normalizeVersion(tagName);

        String bestName = null;
        String bestBrowserUrl = null;
        String bestApiUrl = null;
        long bestSize = 0L;

        Matcher assetM = ASSET_BLOCK_PATTERN.matcher(json);
        while (assetM.find()) {
            String block = assetM.group(0);
            String name = assetM.group(1);
            Matcher bUrlM = BROWSER_URL_PATTERN.matcher(block);
            Matcher aUrlM = ASSET_URL_PATTERN.matcher(block);
            if (!bUrlM.find()) continue;
            String browserUrl = bUrlM.group(1);
            String apiUrl = aUrlM.find() ? aUrlM.group(1) : browserUrl;

            long size = 0L;
            Matcher szM = SIZE_PATTERN.matcher(block);
            if (szM.find()) {
                try {
                    size = Long.parseLong(szM.group(1));
                } catch (NumberFormatException ignored) {
                }
            }

            boolean isPreferred = name.toLowerCase(Locale.US).startsWith("nexusshell");
            if (bestName == null || isPreferred) {
                bestName = name;
                bestBrowserUrl = browserUrl;
                bestApiUrl = apiUrl;
                bestSize = size;
                if (isPreferred) break;
            }
        }

        if (bestBrowserUrl == null) return null;

        String notes = "";
        Matcher bodyM = BODY_PATTERN.matcher(json);
        if (bodyM.find()) {
            notes = bodyM.group(1)
                    .replace("\\n", "\n")
                    .replace("\\r", "")
                    .replace("\\\"", "\"");
        }
        return new ReleaseInfo(version, tagName, bestBrowserUrl, bestApiUrl, bestName, bestSize, notes);
    }

    private static int parseIntSafe(String part) {
        try {
            return Integer.parseInt(part.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
