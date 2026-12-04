package com.ahmed.agyhub.mobile;

import android.content.Context;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class McpConfigManager {

    public static final String BRIDGE_SERVER_NAME = "android-bridge";

    public static final class McpEntry {
        public final String name;
        public final String serverUrl;
        public final boolean disabled;

        public McpEntry(String name, String serverUrl, boolean disabled) {
            this.name = name; this.serverUrl = serverUrl; this.disabled = disabled;
        }
    }

    private McpConfigManager() {}

    public static synchronized void upsertAndroidBridge(Context ctx, String serverUrl, String bearerToken) {
        try {
            JSONObject entry = new JSONObject().put("serverUrl", serverUrl).put("disabled", false)
                    .put("headers", new JSONObject().put("Authorization", "Bearer " + bearerToken));
            upsertRawServer(ctx, BRIDGE_SERVER_NAME, entry);
        } catch (Exception ignored) {}
    }

    public static synchronized void addRemoteHttpServer(Context ctx, String name, String url, String authHeader)
            throws IOException, JSONException {
        String cleanName = name == null ? "" : name.trim(), cleanUrl = url == null ? "" : url.trim();
        if (cleanName.isEmpty() || cleanUrl.isEmpty()) throw new IllegalArgumentException("الاسم والرابط مطلوبان.");
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://"))
            throw new IllegalArgumentException("يجب أن يبدأ الرابط بـ https:// أو http://");
        JSONObject entry = new JSONObject().put("serverUrl", cleanUrl).put("disabled", false);
        if (authHeader != null && !authHeader.trim().isEmpty()) {
            JSONObject headers = new JSONObject();
            String h = authHeader.trim(); int colon = h.indexOf(':');
            if (colon > 0) headers.put(h.substring(0, colon).trim(), h.substring(colon + 1).trim());
            else headers.put("Authorization", h.startsWith("Bearer ") ? h : "Bearer " + h);
            entry.put("headers", headers);
        }
        upsertRawServer(ctx, cleanName, entry);
    }

    public static synchronized void upsertRawServer(Context ctx, String name, JSONObject serverObj)
            throws IOException, JSONException {
        JSONObject root = McpConfigStore.readRoot(ctx);
        JSONObject servers = root.optJSONObject("mcpServers");
        if (servers == null) { servers = new JSONObject(); root.put("mcpServers", servers); }
        servers.put(name, serverObj);
        McpConfigStore.writeRoot(ctx, root);
    }

    public static synchronized boolean removeServer(Context ctx, String name) {
        try {
            JSONObject root = McpConfigStore.readRoot(ctx);
            JSONObject servers = root.optJSONObject("mcpServers");
            if (servers == null || !servers.has(name)) return false;
            servers.remove(name);
            McpConfigStore.writeRoot(ctx, root);
            return true;
        } catch (Exception e) { return false; }
    }

    public static synchronized List<McpEntry> listServers(Context ctx) {
        List<McpEntry> list = new ArrayList<>();
        try {
            JSONObject servers = McpConfigStore.readRoot(ctx).optJSONObject("mcpServers");
            if (servers == null) return list;
            Iterator<String> keys = servers.keys();
            while (keys.hasNext()) {
                String k = keys.next(); JSONObject obj = servers.optJSONObject(k);
                if (obj != null) list.add(new McpEntry(k, obj.optString("serverUrl", obj.optString("command", "(custom)")),
                        obj.optBoolean("disabled", false)));
            }
        } catch (Exception ignored) {}
        return list;
    }
}
