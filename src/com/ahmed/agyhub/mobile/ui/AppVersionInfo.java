package com.ahmed.agyhub.mobile.ui;

import android.content.Context;
import android.content.pm.PackageInfo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Reads the installed Nexus Shell app version and the bundled Antigravity CLI version
 * from PackageManager and assets/antigravity_version.txt.
 */
public final class AppVersionInfo {

    private AppVersionInfo() {}

    public static String getAppVersion(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "0.0.0";
        } catch (Exception e) {
            return "0.0.0";
        }
    }

    public static String getAntigravityCliVersion(Context ctx) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                ctx.getAssets().open("antigravity_version.txt"), StandardCharsets.UTF_8))) {
            String line = br.readLine();
            if (line != null && !line.trim().isEmpty()) {
                return line.trim();
            }
        } catch (IOException ignored) {
        }
        return "غير معروف";
    }

    public static String formatSummaryLine(Context ctx) {
        return "Antigravity v" + getAppVersion(ctx)
                + " | Antigravity CLI v" + getAntigravityCliVersion(ctx);
    }
}
