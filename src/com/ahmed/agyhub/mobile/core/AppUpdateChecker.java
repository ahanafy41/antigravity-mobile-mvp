package com.ahmed.agyhub.mobile.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java GitHub Releases parser and version check facade.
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

    private static final Pattern TAG_PAT = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern BODY_PAT = Pattern.compile("\"body\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern NAME_PAT = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+\\.apk)\"");
    private static final Pattern API_PAT = Pattern.compile("\"url\"\\s*:\\s*\"(https://api\\.github\\.com/repos/[^\"]+/releases/assets/\\d+)\"");
    private static final Pattern DL_PAT = Pattern.compile("\"browser_download_url\"\\s*:\\s*\"(https://[^\"]+\\.apk)\"");
    private static final Pattern SIZE_PAT = Pattern.compile("\"size\"\\s*:\\s*(\\d+)");

    private AppUpdateChecker() {}

    public static int compareVersions(String a, String b) {
        return VersionComparator.compare(a, b);
    }

    public static boolean isNewerVersion(String candidate, String current) {
        return VersionComparator.compare(candidate, current) > 0;
    }

    public static ReleaseInfo parseGitHubReleaseJson(String json) {
        if (json == null || json.isEmpty()) return null;
        Matcher tagM = TAG_PAT.matcher(json);
        if (!tagM.find()) return null;
        String tagName = tagM.group(1);

        int bestRank = -1;
        String bestName = null, bestUrl = null, bestApi = null;
        long bestSize = 0L;

        for (String block : JsonArraySplitter.extractObjects(json, "assets")) {
            Matcher nm = NAME_PAT.matcher(block);
            Matcher dl = DL_PAT.matcher(block);
            if (!nm.find() || !dl.find()) continue;
            String name = nm.group(1);
            String low = name.toLowerCase(Locale.US);
            int rank = low.startsWith("antigravity-v") ? 3
                    : (low.startsWith("nexusshell") ? 2 : (low.startsWith("antigravity-mvp") ? 1 : 0));
            if (rank > bestRank) {
                bestRank = rank;
                bestName = name;
                bestUrl = dl.group(1);
                Matcher ap = API_PAT.matcher(block);
                bestApi = ap.find() ? ap.group(1) : bestUrl;
                Matcher sz = SIZE_PAT.matcher(block);
                bestSize = sz.find() ? parseLongSafe(sz.group(1)) : 0L;
            }
        }
        if (bestUrl == null) return null;

        Matcher bm = BODY_PAT.matcher(json);
        String notes = bm.find()
                ? bm.group(1).replace("\\n", "\n").replace("\\r", "").replace("\\\"", "\"")
                : "";
        return new ReleaseInfo(VersionComparator.normalize(tagName), tagName,
                bestUrl, bestApi, bestName, bestSize, notes);
    }

    private static long parseLongSafe(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
