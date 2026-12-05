package com.ahmed.agyhub.mobile.desktop;

import android.content.Context;
import com.ahmed.agyhub.mobile.LinuxEnv;
import java.io.File;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * Spawns Google's pristine official Linux ARM64 language_server natively inside Debian PRoot.
 * On ARMv8.2+ (dotprod) CPUs it runs untouched; on ARMv8.0/8.1 CPUs it attaches the tiny
 * LD_PRELOAD libdotprod_compat.so shim for full native speed without modifying Google's binary.
 */
public final class DesktopProcessFactory {

    private static final String API_URL = "https://generativelanguage.googleapis.com";
    private static final String CLOUD_CODE_URL = "https://daily-cloudcode-pa.googleapis.com";

    private DesktopProcessFactory() {}

    public static String generateCsrfToken() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder(32);
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    public static ProcessBuilder createBuilder(Context ctx, int port, String csrfToken) {
        LinuxEnv.ensureRuntimeHelpers(ctx);
        String ver = DesktopEnginePrefs.getInstalledVersion(ctx);
        if (ver.isEmpty()) ver = "2.38.0";

        List<String> args = new ArrayList<>();
        if (!DesktopEnginePrefs.deviceSupportsDotprod() && DesktopCompatLib.ensureExtracted(ctx)) {
            args.add("/usr/bin/env");
            args.add("LD_PRELOAD=" + DesktopCompatLib.LINUX_LIB_PATH);
        }
        args.add(DesktopEnginePrefs.LINUX_LS_PATH);
        args.add("--standalone");
        args.add("--override_ide_name"); args.add("antigravity");
        args.add("--subclient_type"); args.add("hub");
        args.add("--override_ide_version"); args.add(ver);
        args.add("--override_user_agent_name"); args.add("antigravity");
        args.add("--https_server_port"); args.add(String.valueOf(port));
        args.add("--app_data_dir"); args.add("antigravity");
        args.add("--api_server_url"); args.add(API_URL);
        args.add("--cloud_code_endpoint"); args.add(CLOUD_CODE_URL);
        args.add("--enable_sidecars");

        ProcessBuilder pb = LinuxEnv.buildProotProcess(ctx, "/root/workspace", args.toArray(new String[0]));
        pb.environment().put("ANTIGRAVITY_SERVER_CSRF_TOKEN", csrfToken);
        pb.environment().put("AGY_REQUIRE_AUTHENTICATED_UI_BOOTSTRAP", "1");
        pb.environment().put("ANTIGRAVITY_VSCODE_HOST", "1");
        pb.environment().put("NODE_OPTIONS", "--dns-result-order=ipv4first");
        File devNull = new File("/dev/null");
        if (devNull.exists()) pb.redirectInput(ProcessBuilder.Redirect.from(devNull));
        return pb;
    }
}
