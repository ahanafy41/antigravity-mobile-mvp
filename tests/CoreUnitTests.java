import com.ahmed.agyhub.mobile.core.AppUpdateChecker;
import com.ahmed.agyhub.mobile.core.BridgePolicy;
import com.ahmed.agyhub.mobile.core.BrowserJsCodec;
import com.ahmed.agyhub.mobile.core.BrowserLocalNetworkPolicy;
import com.ahmed.agyhub.mobile.core.BrowserPopupPolicy;
import com.ahmed.agyhub.mobile.core.BrowserTabPolicy;
import com.ahmed.agyhub.mobile.core.BrowserUrlPolicy;
import com.ahmed.agyhub.mobile.core.DesktopReleaseParser;
import com.ahmed.agyhub.mobile.core.FileManagerPolicy;
import com.ahmed.agyhub.mobile.core.HubOutputParser;
import com.ahmed.agyhub.mobile.core.LinuxEnvConfigDefaults;
import com.ahmed.agyhub.mobile.core.PluginCatalogParser;
import com.ahmed.agyhub.mobile.core.SetupProgressFormatter;
import com.ahmed.agyhub.mobile.core.TarPathUtils;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-JVM unit tests for core/ package (zero android.jar / zero external dependencies).
 * Runs in GitHub Actions CI BEFORE APK compilation and signing.
 */
public final class CoreUnitTests {

    private static int passed = 0;

    public static void main(String[] args) {
        testBridgePolicy();
        testHubOutputParser();
        testTarPathUtils();
        testSetupProgressFormatter();
        testAppUpdateChecker();
        testPluginCatalogParser();
        testBrowserUrlPolicy();
        testBrowserPopupAndLocalNetworkPolicy();
        testBrowserTabPolicy();
        testDesktopReleaseParser();
        testFileManagerPolicy();
        testLinuxEnvConfigDefaults();
        System.out.println("ALL CORE UNIT TESTS PASSED (" + passed + " assertions)");
    }

    private static void testBridgePolicy() {
        check(BridgePolicy.constantTimeEquals("Bearer abc123", "Bearer abc123"), "constantTimeEquals match");
        check(!BridgePolicy.constantTimeEquals("Bearer abc123", "Bearer abc124"), "constantTimeEquals mismatch");
        check(!BridgePolicy.constantTimeEquals("short", "longer"), "constantTimeEquals diff len");
        check(!BridgePolicy.constantTimeEquals(null, "abc"), "constantTimeEquals null left");
        check(!BridgePolicy.constantTimeEquals("abc", null), "constantTimeEquals null right");

        check(BridgePolicy.isLocalHost("127.0.0.1"), "isLocalHost 127.0.0.1");
        check(BridgePolicy.isLocalHost("localhost"), "isLocalHost localhost");
        check(BridgePolicy.isLocalHost("LOCALHOST"), "isLocalHost uppercase");
        check(!BridgePolicy.isLocalHost("192.168.1.5"), "isLocalHost lan ip rejected");
        check(!BridgePolicy.isLocalHost("example.com"), "isLocalHost external rejected");
        check(!BridgePolicy.isLocalHost(null), "isLocalHost null rejected");

        check(BridgePolicy.isAllowedHttpUrl("https://google.com"), "https allowed");
        check(BridgePolicy.isAllowedHttpUrl("http://127.0.0.1:4410"), "http allowed");
        check(!BridgePolicy.isAllowedHttpUrl("file:///sdcard/a.jpg"), "file:// rejected");
        check(!BridgePolicy.isAllowedHttpUrl("javascript:alert(1)"), "javascript: rejected");

        check(BridgePolicy.isAllowedStorageFilePath("/sdcard/Download/photo.jpg"), "/sdcard allowed");
        check(BridgePolicy.isAllowedStorageFilePath("/storage/9C33-6BBD/video.mp4"), "/storage allowed");
        check(BridgePolicy.isAllowedStorageFilePath("/ext_sd/notes.txt"), "/ext_sd allowed");
        check(!BridgePolicy.isAllowedStorageFilePath("/sdcard/../data/data/secret"), "path traversal rejected");
        check(!BridgePolicy.isAllowedStorageFilePath("/etc/passwd"), "/etc rejected");
        check(!BridgePolicy.isAllowedStorageFilePath("/sdcard/bad\0name"), "null byte rejected");
        check(!BridgePolicy.isAllowedStorageFilePath(null), "null path rejected");

        check(BridgePolicy.isAllowedOpenTarget("https://example.com"), "open target https");
        check(BridgePolicy.isAllowedOpenTarget("/sdcard/test.pdf"), "open target sdcard");
        check(!BridgePolicy.isAllowedOpenTarget("content://com.android.contacts/1"), "open target content rejected");
        check(!BridgePolicy.isAllowedOpenTarget("tel:12345"), "open target tel rejected");

        check(BridgePolicy.containsArabic("مرحباً أحمد"), "containsArabic true");
        check(BridgePolicy.containsArabic("Hello عالم"), "containsArabic mixed");
        check(!BridgePolicy.containsArabic("Nexus Shell 0.6.0"), "containsArabic false");
        check(!BridgePolicy.containsArabic(null), "containsArabic null");

        check(BridgePolicy.clampInt(-5, 0, 100) == 0, "clampInt min");
        check(BridgePolicy.clampInt(42, 0, 100) == 42, "clampInt mid");
        check(BridgePolicy.clampInt(200, 0, 100) == 100, "clampInt max");
        check(BridgePolicy.clampLong(100L, 500L, 10000L) == 500L, "clampLong min");
        check(BridgePolicy.clampLong(50000L, 500L, 10000L) == 10000L, "clampLong max");
    }

    private static void testHubOutputParser() {
        HubOutputParser.HubUrlMatch m1 = HubOutputParser.parseHubTokenUrl(
                "Hub listening at http://localhost:4412/#t=deadbeef0123 ready");
        check(m1 != null, "parseHubTokenUrl localhost match");
        check(m1.port == 4412, "parseHubTokenUrl port 4412");
        check("http://127.0.0.1:4412/#t=deadbeef0123".equals(m1.normalizedUrl), "localhost normalized to 127.0.0.1");

        HubOutputParser.HubUrlMatch m2 = HubOutputParser.parseHubTokenUrl(
                "URL: http://127.0.0.1:4410/#t=a1b2c3d4");
        check(m2 != null && m2.port == 4410, "parseHubTokenUrl 127.0.0.1 match");
        check(HubOutputParser.parseHubTokenUrl("Listening on http://127.0.0.1:4410/") == null, "no token ignored");
        check(HubOutputParser.parseHubTokenUrl(null) == null, "null line ignored");

        String auth = HubOutputParser.parseGoogleAuthUrl(
                "Please open \"https://accounts.google.com/o/oauth2/v2/auth?client_id=123&scope=openid\" to continue");
        check("https://accounts.google.com/o/oauth2/v2/auth?client_id=123&scope=openid".equals(auth),
                "parseGoogleAuthUrl extracted cleanly");
        check(HubOutputParser.parseGoogleAuthUrl("https://example.com/auth") == null, "non-google url ignored");
    }

    private static void testTarPathUtils() {
        check("usr/bin/bash".equals(TarPathUtils.stripPath("./debian-trixie/usr/bin/bash", 1)), "stripPath 1");
        check("bin/sh".equals(TarPathUtils.stripPath("a/b/bin/sh", 2)), "stripPath 2");
        check(TarPathUtils.stripPath("debian-trixie", 1) == null, "stripPath top dir skipped");
        check(TarPathUtils.stripPath("root/../../etc/passwd", 1) == null, "stripPath traversal blocked");
        check(TarPathUtils.stripPath("", 1) == null, "stripPath empty");

        byte[] zeros = new byte[512];
        check(TarPathUtils.isZeroBlock(zeros), "isZeroBlock true");
        zeros[511] = 1;
        check(!TarPathUtils.isZeroBlock(zeros), "isZeroBlock false");

        byte[] oct = "0000755\0".getBytes(StandardCharsets.US_ASCII);
        check(TarPathUtils.parseOctal(oct, 0, oct.length) == 0755L, "parseOctal 0755");
        check(TarPathUtils.parseOctal("        ".getBytes(StandardCharsets.US_ASCII), 0, 8) == 0L, "parseOctal spaces");

        byte[] str = "hello.txt\0ignored".getBytes(StandardCharsets.US_ASCII);
        check("hello.txt".equals(TarPathUtils.parseString(str, 0, str.length)), "parseString NUL");

        String rec1 = "path=usr/share/doc/ملف.txt\n";
        int len1 = rec1.getBytes(StandardCharsets.UTF_8).length;
        String paxLine = (len1 + String.valueOf(len1 + 3).length() + 1) + " " + rec1;
        Map<String, String> pax = TarPathUtils.parsePax(paxLine.getBytes(StandardCharsets.UTF_8));
        check("usr/share/doc/ملف.txt".equals(pax.get("path")), "parsePax UTF-8 path");
    }

    private static void testSetupProgressFormatter() {
        check(SetupProgressFormatter.downloadBucket(0) == 0, "bucket 0");
        check(SetupProgressFormatter.downloadBucket(24) == 0, "bucket 24 -> 0");
        check(SetupProgressFormatter.downloadBucket(25) == 25, "bucket 25");
        check(SetupProgressFormatter.downloadBucket(74) == 50, "bucket 74 -> 50");
        check(SetupProgressFormatter.downloadBucket(100) == 100, "bucket 100");
        check(SetupProgressFormatter.overallDownloadPercent(50) == 20, "overallDownloadPercent 50 -> 20");

        SetupProgressFormatter.AptStage s1 = SetupProgressFormatter.mapAptLineToStage("Hit:1 http://deb.debian.org trixie InRelease");
        check(s1 != null && "updating".equals(s1.key), "apt Hit -> updating");
        SetupProgressFormatter.AptStage s2 = SetupProgressFormatter.mapAptLineToStage("Need to get 42.1 MB of archives.");
        check(s2 != null && "downloading".equals(s2.key), "apt Need to get -> downloading");
        SetupProgressFormatter.AptStage s3 = SetupProgressFormatter.mapAptLineToStage("Unpacking python3 (3.13.2) ...");
        check(s3 != null && "installing".equals(s3.key), "apt Unpacking -> installing");
        SetupProgressFormatter.AptStage s4 = SetupProgressFormatter.mapAptLineToStage("Generating public/private ed25519 key pair.");
        check(s4 != null && "ssh".equals(s4.key), "ssh-keygen -> ssh");
        check(SetupProgressFormatter.mapAptLineToStage("Selecting previously unselected package foo.") == null,
                "noisy apt line suppressed");
    }

    private static void testAppUpdateChecker() {
        check(AppUpdateChecker.isNewerVersion("0.6.2", "0.6.1"), "0.6.2 > 0.6.1");
        check(AppUpdateChecker.isNewerVersion("v0.7.0", "0.6.2"), "v0.7.0 > 0.6.2");
        check(!AppUpdateChecker.isNewerVersion("0.6.1", "0.6.1"), "same version not newer");
        check(!AppUpdateChecker.isNewerVersion("0.6.0", "0.6.1"), "older version not newer");
        check(AppUpdateChecker.compareVersions("0.10.0", "0.6.2") > 0, "0.10.0 > 0.6.2 numeric");

        String sampleJson = "{"
                + "\"tag_name\":\"v0.6.2\","
                + "\"body\":\"Line 1\\nLine 2\","
                + "\"assets\":["
                + "{\"url\":\"https://api.github.com/repos/ahanafy41/antigravity-mobile-mvp/releases/assets/1\",\"name\":\"Antigravity-MVP.apk\",\"uploader\":{\"login\":\"github-actions[bot]\"},\"size\":63000000,\"browser_download_url\":\"https://github.com/ahanafy41/antigravity-mobile-mvp/releases/download/v0.6.2/Antigravity-MVP.apk\"},"
                + "{\"url\":\"https://api.github.com/repos/ahanafy41/antigravity-mobile-mvp/releases/assets/2\",\"name\":\"NexusShell-v0.6.2.apk\",\"uploader\":{\"login\":\"github-actions[bot]\",\"type\":\"Bot\"},\"size\":63900000,\"browser_download_url\":\"https://github.com/ahanafy41/antigravity-mobile-mvp/releases/download/v0.6.2/NexusShell-v0.6.2.apk\"}"
                + "]}";
        AppUpdateChecker.ReleaseInfo info = AppUpdateChecker.parseGitHubReleaseJson(sampleJson);
        check(info != null, "release JSON parsed");
        check("0.6.2".equals(info.version), "parsed version 0.6.2");
        check("NexusShell-v0.6.2.apk".equals(info.apkName), "preferred NexusShell APK selected");
        check(info.apkSizeBytes == 63900000L, "asset size parsed");
        check("Line 1\nLine 2".equals(info.releaseNotes), "release notes unescaped");
    }

    private static void testPluginCatalogParser() {
        String catalogJson = "{\"attribution\":\"Yhoanes\",\"plugins\":["
                + "{\"id\":\"agy-office-studio\",\"displayName\":\"AGY Office Studio\",\"version\":\"1.0.0\",\"description\":\"Word & Excel\",\"sizeBytes\":531186,\"downloadUrl\":\"https://github.com/ahanafy41/antigravity-mobile-mvp/releases/download/android-plugins/agy-office-studio.zip\"},"
                + "{\"id\":\"github\",\"displayName\":\"GitHub MCP\",\"version\":\"2.1.1-android\",\"description\":\"91 tools\",\"sizeBytes\":8404307,\"downloadUrl\":\"https://github.com/ahanafy41/antigravity-mobile-mvp/releases/download/android-plugins/github.zip\"}"
                + "]}";
        List<PluginCatalogParser.PluginEntry> list = PluginCatalogParser.parseCatalog(catalogJson);
        check(list.size() == 2, "parsed 2 plugins");
        check("agy-office-studio".equals(list.get(0).id), "plugin 0 id");
        check(list.get(0).sizeBytes == 531186L, "plugin 0 size");
        check("github".equals(list.get(1).id), "plugin 1 id");
    }

    private static void testBrowserUrlPolicy() {
        check("https://example.com".equals(BrowserUrlPolicy.normalizeHttpUrl("example.com")), "bare domain -> https");
        check("https://example.com/a?b=1".equals(BrowserUrlPolicy.normalizeHttpUrl("https://example.com/a?b=1")), "https kept");
        check("http://127.0.0.1:7681/apps".equals(BrowserUrlPolicy.normalizeHttpUrl("127.0.0.1:7681/apps")), "loopback -> http");
        check("http://localhost:3000".equals(BrowserUrlPolicy.normalizeHttpUrl("localhost:3000")), "localhost -> http");
        check(BrowserUrlPolicy.normalizeHttpUrl("javascript:alert(1)") == null, "javascript blocked");
        check(BrowserUrlPolicy.normalizeHttpUrl("file:///etc/passwd") == null, "file blocked");
        check(BrowserUrlPolicy.normalizeHttpUrl("content://settings/system") == null, "content blocked");
        check(BrowserUrlPolicy.normalizeHttpUrl("data:text/html,hi") == null, "data blocked");
        check(BrowserUrlPolicy.normalizeHttpUrl("  ") == null, "blank blocked");
        check(BrowserUrlPolicy.normalizeHttpUrl("https://bad\nurl.com") == null, "control char blocked");
        check("a\\'b\\\"c\\nd".equals(BrowserJsCodec.escapeJsString("a'b\"c\nd")), "escapeJsString");
        check("hello\n\"world\"".equals(BrowserJsCodec.unquoteEvalResult("\"hello\\n\\\"world\\\"\"")), "unquoteEvalResult string");
        check("".equals(BrowserJsCodec.unquoteEvalResult("null")), "unquoteEvalResult null");
        check("{\"ok\":true}".equals(BrowserJsCodec.unquoteEvalResult("{\"ok\":true}")), "unquoteEvalResult json");
    }

    private static void testBrowserTabPolicy() {
        check(BrowserTabPolicy.isValidTabId("tab-1"), "valid tab id");
        check(BrowserTabPolicy.isValidTabId("agent_tab_2"), "valid underscore tab id");
        check(!BrowserTabPolicy.isValidTabId(""), "empty tab id rejected");
        check(!BrowserTabPolicy.isValidTabId("tab 1"), "space tab id rejected");
        check(!BrowserTabPolicy.isValidTabId("../bad"), "traversal tab id rejected");
        check("tab-3".equals(BrowserTabPolicy.nextTabId(3)), "nextTabId 3");
        check("tab-1".equals(BrowserTabPolicy.nextTabId(0)), "nextTabId clamps min 1");
        check(BrowserTabPolicy.canOpenTab(0), "canOpenTab 0");
        check(BrowserTabPolicy.canOpenTab(BrowserTabPolicy.MAX_TABS - 1), "canOpenTab max-1");
        check(!BrowserTabPolicy.canOpenTab(BrowserTabPolicy.MAX_TABS), "canOpenTab at max blocked");
        check(BrowserTabPolicy.pickFallbackIndex(0, 0) == -1, "fallback empty");
        check(BrowserTabPolicy.pickFallbackIndex(0, 2) == 0, "fallback first");
        check(BrowserTabPolicy.pickFallbackIndex(2, 2) == 1, "fallback last");
        check("flow.google.com".equals(BrowserTabPolicy.extractHostLabel("https://www.flow.google.com/project/1")), "extractHostLabel strips www");
        check("".equals(BrowserTabPolicy.extractHostLabel("about:blank")), "extractHostLabel about:blank");
        check("1: Google Flow [PC]".equals(BrowserTabPolicy.formatTabLabel(1, "Google Flow", "https://flow.google.com", true)), "formatTabLabel desktop");
        check("2: flow.google.com".equals(BrowserTabPolicy.formatTabLabel(2, "", "https://flow.google.com/x", false)), "formatTabLabel fallback host");
        check(BrowserTabPolicy.buildDesktopViewportScript(true).contains("width=1280"), "desktop viewport script width 1280");
        check(BrowserTabPolicy.buildDesktopViewportScript(false).contains("width=device-width"), "mobile viewport script");
        check(BrowserTabPolicy.isAgentOwned("agent"), "isAgentOwned true");
        check(!BrowserTabPolicy.isAgentOwned("user"), "isAgentOwned false");
    }

    private static void testDesktopReleaseParser() {
        String html = "<a href=\"https://storage.googleapis.com/antigravity-public/antigravity-hub/2.38.0-4725664708952064/linux-arm/Antigravity.tar.gz\">ARM64</a>";
        DesktopReleaseParser.DesktopRelease rel = DesktopReleaseParser.parseDownloadPage(html);
        check(rel != null && "2.38.0".equals(rel.version), "desktop release version parsed");
        check(rel.downloadUrl.endsWith("/linux-arm/Antigravity.tar.gz"), "desktop arm64 tarball url parsed");
        check(DesktopReleaseParser.parseDownloadPage("<html>no link</html>") == null, "missing tarball null");

        DesktopReleaseParser.PortMatch pm = DesktopReleaseParser.parseListenPort(
                "Language server listening on random port at 43051 for HTTPS (gRPC)");
        check(pm != null && pm.port == 43051 && pm.https, "desktop https port parsed");
        check("abc123".equals(DesktopReleaseParser.parseBootstrapToken("{\"bootstrapToken\":\"abc123\"}")), "bootstrap token parsed");
        check("https://accounts.google.com/o/oauth2/auth?x=1".equals(
                DesktopReleaseParser.parseOpenUrlLine("ANTIGRAVITY_OPEN_URL: https://accounts.google.com/o/oauth2/auth?x=1")), "open url parsed");
        check(DesktopReleaseParser.cpuSupportsDotprod("Features\t: fp asimd asimddp crc32\n"), "dotprod present");
        check(!DesktopReleaseParser.cpuSupportsDotprod("Features\t: fp asimd crc32 atomics\n"), "dotprod absent");
    }

    private static void testFileManagerPolicy() {
        check(FileManagerPolicy.isValidEntryName("notes.txt"), "valid file name");
        check(FileManagerPolicy.isValidEntryName(".env"), "valid dotfile");
        check(!FileManagerPolicy.isValidEntryName(""), "empty name rejected");
        check(!FileManagerPolicy.isValidEntryName(".."), "dotdot rejected");
        check(!FileManagerPolicy.isValidEntryName("a/b"), "slash rejected");
        check(!FileManagerPolicy.isValidEntryName("bad\0name"), "null byte rejected");

        String rf = "/data/user/0/com.ahmed.agyhub.mobile/files/debian-rootfs";
        String sd = "/storage/emulated/0";
        String ext = "/storage/9C33-6BBD";
        check("/root/app.py".equals(FileManagerPolicy.toLinuxPath(rf + "/root/app.py", rf, sd, ext)), "rootfs path mapped");
        check("/".equals(FileManagerPolicy.toLinuxPath(rf, rf, sd, ext)), "rootfs root mapped");
        check("/sdcard/Download".equals(FileManagerPolicy.toLinuxPath(sd + "/Download", rf, sd, ext)), "sdcard path mapped");
        check("/ext_sd/books".equals(FileManagerPolicy.toLinuxPath(ext + "/books", rf, sd, ext)), "ext_sd path mapped");

        check("512 بايت".equals(FileManagerPolicy.formatSizeArabic(512)), "format bytes");
        check("2.0 كيلوبايت".equals(FileManagerPolicy.formatSizeArabic(2048)), "format kb");
        check(FileManagerPolicy.isLikelyTextFile("Main.java", null), "java is text");
        check(!FileManagerPolicy.isLikelyTextFile("bin.so", new byte[]{0x7f, 'E', 'L', 'F', 0}), "elf binary detected");
        check(FileManagerPolicy.isLikelyTextFile("README", "hello\nworld".getBytes(StandardCharsets.UTF_8)), "utf8 text detected");

        List<String> lines = FileManagerPolicy.splitLines("a\r\nb\nc");
        check(lines.size() == 3 && "b".equals(lines.get(1)), "splitLines CRLF");
        check("a\nb\nc".equals(FileManagerPolicy.joinLines(lines)), "joinLines roundtrip");
        check("سطر 2: (سطر فارغ)".equals(FileManagerPolicy.formatLineLabel(2, "")), "format empty line label");
        check("سطر 1: hi".equals(FileManagerPolicy.formatLineLabel(1, "hi")), "format non-empty line label");
    }

    private static void testLinuxEnvConfigDefaults() {
        check(LinuxEnvConfigDefaults.EXTRA_AGENT_APT.contains("ripgrep"), "extra apt has ripgrep");
        check(LinuxEnvConfigDefaults.EXTRA_AGENT_APT.contains("fd-find"), "extra apt has fd-find");
        check(LinuxEnvConfigDefaults.EXTRA_AGENT_APT.contains("gh"), "extra apt has gh");
        check(LinuxEnvConfigDefaults.NODE_OPTIONS_VALUE.contains("--max-old-space-size=1024"), "node heap limit set");
        check(LinuxEnvConfigDefaults.NODE_OPTIONS_VALUE.contains("--dns-result-order=ipv4first"), "node ipv4first set");

        Map<String, String> env = new HashMap<>();
        LinuxEnvConfigDefaults.applyProotEnv(env);
        check("cat".equals(env.get("PAGER")), "PAGER=cat applied");
        check("cat".equals(env.get("GIT_PAGER")), "GIT_PAGER=cat applied");
        check("-j2".equals(env.get("MAKEFLAGS")), "MAKEFLAGS=-j2 applied");
        LinuxEnvConfigDefaults.applyProotEnv(null);

        String guide = LinuxEnvConfigDefaults.buildDefaultGeminiGuide();
        check(guide.contains("agy-android"), "guide documents agy-android");
        check(guide.contains("/root/workspace"), "guide documents /root/workspace");
        check(guide.contains("/sdcard") && guide.contains("/ext_sd"), "guide documents storage paths");
    }

    private static void testBrowserPopupAndLocalNetworkPolicy() {
        check(BrowserPopupPolicy.canOpenPopup(0), "popup depth 0 allowed");
        check(BrowserPopupPolicy.canOpenPopup(1), "popup depth 1 allowed");
        check(!BrowserPopupPolicy.canOpenPopup(BrowserPopupPolicy.MAX_POPUP_DEPTH), "popup max depth blocked");
        check(!BrowserPopupPolicy.canOpenPopup(-1), "negative popup depth blocked");
        check(BrowserPopupPolicy.isAllowedPopupUrl("about:blank"), "about:blank popup allowed");
        check(BrowserPopupPolicy.isAllowedPopupUrl("https://accounts.google.com/o/oauth2/auth"), "https popup allowed");
        check(!BrowserPopupPolicy.isAllowedPopupUrl("javascript:alert(1)"), "javascript popup blocked");
        check(!BrowserPopupPolicy.isAllowedPopupUrl("file:///etc/passwd"), "file popup blocked");

        check(BrowserLocalNetworkPolicy.isPrivateLanHost("192.168.1.1"), "192.168.1.1 is private");
        check(BrowserLocalNetworkPolicy.isPrivateLanHost("10.0.0.1"), "10.0.0.1 is private");
        check(BrowserLocalNetworkPolicy.isPrivateLanHost("172.16.0.1"), "172.16.0.1 is private");
        check(BrowserLocalNetworkPolicy.isPrivateLanHost("172.31.255.254"), "172.31.x.x is private");
        check(!BrowserLocalNetworkPolicy.isPrivateLanHost("172.32.0.1"), "172.32.0.1 is public");
        check(BrowserLocalNetworkPolicy.isPrivateLanHost("router.local"), ".local is private");
        check(BrowserLocalNetworkPolicy.isPrivateLanUrl("https://192.168.1.1:8443/login"), "router https url is private");
        check(!BrowserLocalNetworkPolicy.isPrivateLanHost("192.168.1.1.evil.com"), "spoofed lan host rejected");
        check(!BrowserLocalNetworkPolicy.isPrivateLanUrl("https://accounts.google.com"), "google is public");

        check("http://192.168.1.1".equals(BrowserUrlPolicy.normalizeHttpUrl("192.168.1.1")), "router IP defaults to http");
        check("http://10.0.0.1:8080/status".equals(BrowserUrlPolicy.normalizeHttpUrl("10.0.0.1:8080/status")), "lan IP port defaults to http");
        check("https://tiktok.com".equals(BrowserUrlPolicy.normalizeHttpUrl("tiktok.com")), "public domain defaults to https");
    }

    private static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError("FAILED: " + label);
        }
        passed++;
    }
}
