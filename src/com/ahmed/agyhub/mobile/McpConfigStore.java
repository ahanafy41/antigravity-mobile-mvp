package com.ahmed.agyhub.mobile;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * File I/O persistence for ~/.gemini/config/mcp_config.json.
 */
final class McpConfigStore {

    private McpConfigStore() {}

    static File getConfigFile(Context ctx) {
        File configDir = new File(LinuxEnv.getPersistentGeminiDir(ctx), "config");
        if (!configDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            configDir.mkdirs();
        }
        return new File(configDir, "mcp_config.json");
    }

    static JSONObject readRoot(Context ctx) {
        File f = getConfigFile(ctx);
        if (!f.exists()) return new JSONObject();
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            String txt = new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
            return txt.isEmpty() ? new JSONObject() : new JSONObject(txt);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static void writeRoot(Context ctx, JSONObject root) throws IOException, JSONException {
        byte[] bytes = (root.toString(2) + "\n").getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream fos = new FileOutputStream(getConfigFile(ctx))) {
            fos.write(bytes);
        }
    }
}
