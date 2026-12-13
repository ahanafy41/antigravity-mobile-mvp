package com.ahmed.agyhub.mobile.linux;

import android.content.Context;

import com.ahmed.agyhub.mobile.core.LinuxEnvConfigDefaults;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

/**
 * Writes a default /root/.gemini/GEMINI.md guide once without overwriting user edits.
 */
public final class GeminiEnvGuideWriter {

    private GeminiEnvGuideWriter() {}

    public static void writeIfMissing(Context ctx) throws IOException {
        File geminiDir = LinuxPaths.getPersistentGeminiDir(ctx);
        writeIfMissingInDir(geminiDir);
    }

    public static void writeIfMissingInDir(File geminiDir) throws IOException {
        if (geminiDir == null) {
            return;
        }
        if (!geminiDir.exists() && !geminiDir.mkdirs()) {
            throw new IOException("Failed to create persistent .gemini directory.");
        }
        File guideFile = new File(geminiDir, LinuxEnvConfigDefaults.GEMINI_GUIDE_FILENAME);
        if (guideFile.exists()) {
            return;
        }
        try (OutputStreamWriter writer = new OutputStreamWriter(
                new FileOutputStream(guideFile), StandardCharsets.UTF_8)) {
            writer.write(LinuxEnvConfigDefaults.buildDefaultGeminiGuide());
        }
    }
}
