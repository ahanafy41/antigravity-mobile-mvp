package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import android.os.Environment;

import com.ahmed.agyhub.mobile.LinuxEnv;

import java.io.File;

public final class BridgeOutputFileResolver {

    private BridgeOutputFileResolver() {
    }

    public static File resolve(Context ctx, String requestedPath, String defaultFilename) {
        String p = requestedPath == null ? "" : requestedPath.trim();
        if (!p.isEmpty()) {
            File f = p.startsWith("/root/")
                    ? new File(LinuxEnv.getRootfsDir(ctx), p.substring(1))
                    : new File(p);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            return f;
        }
        File dl = new File(Environment.getExternalStorageDirectory(), "Download");
        if (dl.exists() && dl.canWrite()) return new File(dl, defaultFilename);
        return new File(ctx.getCacheDir(), defaultFilename);
    }
}
