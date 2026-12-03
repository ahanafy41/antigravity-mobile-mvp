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
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Safe manager for ~/.gemini/config/mcp_config.json matching Antigravity CLI's official HTTP MCP schema:
 * { "mcpServers": { "<name>": { "serverUrl": "...", "headers": {...}, "disabled": false } } }
 */
public final class McpConfigManager {

    public static final String BRIDGE_SERVER_NAME = "android-bridge";

    public static final class McpEntry {
        public final String name;
        public final String serverUrl;
        public final boolean disabled;

        public McpEntry(String name, String serverUrl, boolean disabled) {
            this.name = name;
            this.serverUrl = serverUrl;
            this.disabled = disabled;
        }
    }

    private McpConfigManager() {}

    public static File getConfigFile(Context ctx) {
        File geminiDir = LinuxEnv.getPersistentGeminiDir(ctx);
        File configDir = new File(geminiDir, "config");
        if (!configDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            configDir.mkdirs();
        }
        return new File(configDir, "mcp_config.json");
    }

    public static synchronized void upsertAndroidBridge(Context ctx, String serverUrl, String bearerToken) {
        try {
            JSONObject root = readRoot(ctx);
            JSONObject servers = root.optJSONObject("mcpServers");
            if (servers == null) {
                servers = new JSONObject();
                root.put("mcpServers", servers);
            }
            JSONObject entry = servers.optJSONObject(BRIDGE_SERVER_NAME);
            if (entry == null) {
                entry = new JSONObject();
            }
            entry.put("serverUrl", serverUrl);
            entry.put("disabled", false);
            JSONObject headers = new JSONObject();
            headers.put("Authorization", "Bearer " + bearerToken);
            entry.put("headers", headers);

            servers.put(BRIDGE_SERVER_NAME, entry);
            writeRoot(ctx, root);
        } catch (Exception ignored) {
        }
    }

    public static synchronized void addRemoteHttpServer(Context ctx, String name, String url, String authHeader)
            throws IOException, JSONException {
        String cleanName = name == null ? "" : name.trim();
        String cleanUrl = url == null ? "" : url.trim();
        if (cleanName.isEmpty() || cleanUrl.isEmpty()) {
            throw new IllegalArgumentException("الاسم والرابط مطلوبان.");
        }
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            throw new IllegalArgumentException("يجب أن يبدأ الرابط بـ https:// أو http://");
        }
        JSONObject root = readRoot(ctx);
        JSONObject servers = root.optJSONObject("mcpServers");
        if (servers == null) {
            servers = new JSONObject();
            root.put("mcpServers", servers);
        }
        JSONObject entry = new JSONObject();
        entry.put("serverUrl", cleanUrl);
        entry.put("disabled", false);
        if (authHeader != null && !authHeader.trim().isEmpty()) {
            JSONObject headers = new JSONObject();
            String h = authHeader.trim();
            int colon = h.indexOf(':');
            if (colon > 0) {
                headers.put(h.substring(0, colon).trim(), h.substring(colon + 1).trim());
            } else {
                headers.put("Authorization", h.startsWith("Bearer ") ? h : "Bearer " + h);
            }
            entry.put("headers", headers);
        }
        servers.put(cleanName, entry);
        writeRoot(ctx, root);
    }

    public static synchronized boolean removeServer(Context ctx, String name) {
        try {
            JSONObject root = readRoot(ctx);
            JSONObject servers = root.optJSONObject("mcpServers");
            if (servers == null || !servers.has(name)) return false;
            servers.remove(name);
            writeRoot(ctx, root);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static synchronized void upsertRawServer(Context ctx, String name, JSONObject serverObj)
            throws IOException, JSONException {
        JSONObject root = readRoot(ctx);
        JSONObject servers = root.optJSONObject("mcpServers");
        if (servers == null) {
            servers = new JSONObject();
            root.put("mcpServers", servers);
        }
        servers.put(name, serverObj);
        writeRoot(ctx, root);
    }

    public static synchronized List<McpEntry> listServers(Context ctx) {
        List<McpEntry> list = new ArrayList<>();
        try {
            JSONObject root = readRoot(ctx);
            JSONObject servers = root.optJSONObject("mcpServers");
            if (servers == null) return list;
            Iterator<String> keys = servers.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject obj = servers.optJSONObject(k);
                if (obj == null) continue;
                String url = obj.optString("serverUrl", obj.optString("command", "(custom)"));
                boolean disabled = obj.optBoolean("disabled", false);
                list.add(new McpEntry(k, url, disabled));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static JSONObject readRoot(Context ctx) {
        File f = getConfigFile(ctx);
        if (!f.exists()) return new JSONObject();
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            String txt = new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
            if (txt.isEmpty()) return new JSONObject();
            return new JSONObject(txt);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void writeRoot(Context ctx, JSONObject root) throws IOException, JSONException {
        File f = getConfigFile(ctx);
        byte[] bytes = (root.toString(2) + "\n").getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(bytes);
        }
    }
}
