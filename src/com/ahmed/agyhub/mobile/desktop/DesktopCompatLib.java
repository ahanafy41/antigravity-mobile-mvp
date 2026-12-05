package com.ahmed.agyhub.mobile.desktop;

import android.content.Context;
import com.ahmed.agyhub.mobile.LinuxEnv;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Extracts the tiny bundled libdotprod_compat.so from APK assets into Debian PRoot
 * so ARMv8.0/8.1 CPUs run Google's pristine language_server at full native speed.
 */
public final class DesktopCompatLib {

    public static final String ASSET_NAME = "libdotprod_compat.so";
    public static final String LINUX_LIB_PATH = DesktopEnginePrefs.LINUX_DESKTOP_DIR + "/" + ASSET_NAME;

    private DesktopCompatLib() {}

    public static boolean ensureExtracted(Context ctx) {
        File out = new File(LinuxEnv.getRootfsDir(ctx), "opt/antigravity-desktop/" + ASSET_NAME);
        File dir = out.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        try (InputStream is = ctx.getAssets().open(ASSET_NAME);
             FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
            out.setReadable(true, false);
            out.setExecutable(true, false);
            return out.isFile() && out.length() > 0;
        } catch (Exception e) {
            return out.isFile() && out.length() > 0;
        }
    }
}
