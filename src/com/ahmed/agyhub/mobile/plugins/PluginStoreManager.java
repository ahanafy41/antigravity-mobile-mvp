package com.ahmed.agyhub.mobile.plugins;

import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;

import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.McpConfigManager;
import com.ahmed.agyhub.mobile.core.PluginCatalogParser;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Installs and removes Android ARM64 plugins from the mirrored GitHub release into
 * <filesDir>/.gemini/config/plugins/<id>/ and registers their MCP servers cleanly.
 */
public final class PluginStoreManager {

    public interface ProgressCallback {
        void onProgress(String message);
    }

    private PluginStoreManager() {}

    public static List<PluginCatalogParser.PluginEntry> loadCatalog(Context ctx) {
        try (InputStream is = ctx.getAssets().open("plugins_catalog.json");
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            return PluginCatalogParser.parseCatalog(new String(bos.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return java.util.Collections.emptyList();
        }
    }

    public static File getPluginsDir(Context ctx) {
        File dir = new File(new File(LinuxEnv.getPersistentGeminiDir(ctx), "config"), "plugins");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static boolean isInstalled(Context ctx, String pluginId) {
        File d = new File(getPluginsDir(ctx), pluginId);
        return d.isDirectory() && new File(d, "plugin.json").exists();
    }

    public static void installPlugin(Context ctx, PluginCatalogParser.PluginEntry entry,
                                     ProgressCallback cb) throws Exception {
        if (cb != null) cb.onProgress("جاري تحميل إضافة " + entry.displayName + "...");
        File tmpZip = new File(ctx.getCacheDir(), "plugin_" + entry.id + ".zip");
        downloadFile(entry.downloadUrl, tmpZip);

        File targetDir = new File(getPluginsDir(ctx), entry.id);
        deleteRecursive(targetDir);
        if (!targetDir.mkdirs()) {
            throw new IOException("تعذر إنشاء مجلد الإضافة: " + targetDir.getAbsolutePath());
        }

        if (cb != null) cb.onProgress("جاري فك الإضافة وضبط الصلاحيات...");
        String canonBase = targetDir.getCanonicalPath() + File.separator;
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(tmpZip))) {
            ZipEntry ze;
            byte[] buf = new byte[8192];
            while ((ze = zis.getNextEntry()) != null) {
                String name = ze.getName();
                if (name.contains("..")) continue;
                File out = new File(targetDir, name);
                if (!out.getCanonicalPath().startsWith(canonBase)
                        && !out.getCanonicalPath().equals(targetDir.getCanonicalPath())) {
                    continue;
                }
                if (ze.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    out.mkdirs();
                } else {
                    if (out.getParentFile() != null) {
                        //noinspection ResultOfMethodCallIgnored
                        out.getParentFile().mkdirs();
                    }
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buf)) != -1) fos.write(buf, 0, n);
                    }
                    if (name.contains("/bin/") || name.endsWith(".sh")) {
                        try {
                            Os.chmod(out.getAbsolutePath(), 0755);
                        } catch (ErrnoException ignored) {
                        }
                    }
                }
                zis.closeEntry();
            }
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmpZip.delete();
        }

        registerMcpIfPresent(ctx, entry.id, targetDir);
        if (cb != null) cb.onProgress("تم تثبيت وتفعيل " + entry.displayName + " بنجاح!");
    }

    public static void uninstallPlugin(Context ctx, String pluginId) {
        File targetDir = new File(getPluginsDir(ctx), pluginId);
        File mcpFile = new File(targetDir, "mcp_config.json");
        if (mcpFile.exists()) {
            try {
                JSONObject root = new JSONObject(readFileText(mcpFile));
                JSONObject servers = root.optJSONObject("mcpServers");
                if (servers != null) {
                    Iterator<String> keys = servers.keys();
                    while (keys.hasNext()) {
                        McpConfigManager.removeServer(ctx, keys.next());
                    }
                }
            } catch (Exception ignored) {
            }
        }
        McpConfigManager.removeServer(ctx, pluginId);
        deleteRecursive(targetDir);
    }

    private static void registerMcpIfPresent(Context ctx, String pluginId, File pluginDir) throws Exception {
        File mcpFile = new File(pluginDir, "mcp_config.json");
        if (!mcpFile.exists()) return;
        String raw = readFileText(mcpFile)
                .replace("/data/user/0/com.agy/files", "/root");
        JSONObject root = new JSONObject(raw);
        JSONObject servers = root.optJSONObject("mcpServers");
        if (servers == null) return;
        Iterator<String> keys = servers.keys();
        while (keys.hasNext()) {
            String srvName = keys.next();
            JSONObject srvObj = servers.optJSONObject(srvName);
            if (srvObj != null) {
                srvObj.put("disabled", false);
                McpConfigManager.upsertRawServer(ctx, srvName, srvObj);
            }
        }
    }

    private static String readFileText(File f) throws IOException {
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void downloadFile(String urlStr, File dest) throws IOException {
        String current = urlStr;
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(45000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "Antigravity-PluginStore");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new IOException("Redirect without Location");
                current = loc;
                continue;
            }
            if (code != 200) {
                conn.disconnect();
                throw new IOException("HTTP " + code);
            }
            break;
        }
        if (conn == null) throw new IOException("تعذر فتح الاتصال");
        try (InputStream is = conn.getInputStream();
             FileOutputStream fos = new FileOutputStream(dest)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
        } finally {
            conn.disconnect();
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
