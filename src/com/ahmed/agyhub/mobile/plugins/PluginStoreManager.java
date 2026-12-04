package com.ahmed.agyhub.mobile.plugins;

import android.content.Context;
import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.McpConfigManager;
import com.ahmed.agyhub.mobile.core.PluginCatalogParser;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

public final class PluginStoreManager {
    public interface ProgressCallback { void onProgress(String message); }
    private PluginStoreManager() {}

    public static List<PluginCatalogParser.PluginEntry> loadCatalog(Context ctx) {
        try (InputStream is = ctx.getAssets().open("plugins_catalog.json"); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096]; int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            return PluginCatalogParser.parseCatalog(new String(bos.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) { return Collections.emptyList(); }
    }

    public static File getPluginsDir(Context ctx) {
        File dir = new File(new File(LinuxEnv.getPersistentGeminiDir(ctx), "config"), "plugins");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static boolean isInstalled(Context ctx, String pluginId) {
        File d = new File(getPluginsDir(ctx), pluginId);
        return d.isDirectory() && new File(d, "plugin.json").exists();
    }

    public static void installPlugin(Context ctx, PluginCatalogParser.PluginEntry entry, ProgressCallback cb) throws Exception {
        if (cb != null) cb.onProgress("جاري تحميل إضافة " + entry.displayName + "...");
        File tmpZip = new File(ctx.getCacheDir(), "plugin_" + entry.id + ".zip");
        try {
            PluginHttpDownloader.downloadFile(entry.downloadUrl, tmpZip);
            if (cb != null) cb.onProgress("جاري فك الإضافة وضبط الصلاحيات...");
            File targetDir = new File(getPluginsDir(ctx), entry.id);
            PluginZipExtractor.extractZip(tmpZip, targetDir);
            registerMcpIfPresent(ctx, targetDir);
            if (cb != null) cb.onProgress("تم تثبيت وتفعيل " + entry.displayName + " بنجاح!");
        } finally { tmpZip.delete(); }
    }

    public static void uninstallPlugin(Context ctx, String pluginId) {
        File targetDir = new File(getPluginsDir(ctx), pluginId);
        File mcpFile = new File(targetDir, "mcp_config.json");
        if (mcpFile.exists()) {
            try {
                JSONObject servers = new JSONObject(readFileText(mcpFile)).optJSONObject("mcpServers");
                if (servers != null) {
                    Iterator<String> keys = servers.keys();
                    while (keys.hasNext()) McpConfigManager.removeServer(ctx, keys.next());
                }
            } catch (Exception ignored) {}
        }
        McpConfigManager.removeServer(ctx, pluginId);
        PluginZipExtractor.deleteRecursive(targetDir);
    }

    private static void registerMcpIfPresent(Context ctx, File pluginDir) throws Exception {
        File mcpFile = new File(pluginDir, "mcp_config.json");
        if (!mcpFile.exists()) return;
        String raw = readFileText(mcpFile).replace("/data/user/0/com.agy/files", "/root");
        JSONObject servers = new JSONObject(raw).optJSONObject("mcpServers");
        if (servers == null) return;
        Iterator<String> keys = servers.keys();
        while (keys.hasNext()) {
            String name = keys.next();
            JSONObject obj = servers.optJSONObject(name);
            if (obj != null) { obj.put("disabled", false); McpConfigManager.upsertRawServer(ctx, name, obj); }
        }
    }

    private static String readFileText(File f) throws IOException {
        try (FileInputStream fis = new FileInputStream(f); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096]; int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
