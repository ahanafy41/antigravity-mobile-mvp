package com.ahmed.agyhub.mobile.bridge;

import com.ahmed.agyhub.mobile.core.BridgePolicy;

import java.io.BufferedInputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class BridgeClientHandler {

    private BridgeClientHandler() {
    }

    public static void handle(Socket sock, int port, String authToken, BridgeToolDispatcher dispatcher) {
        try (Socket s = sock) {
            s.setSoTimeout(35000);
            BufferedInputStream in = new BufferedInputStream(s.getInputStream(), 16384);
            OutputStream out = s.getOutputStream();
            String reqLine = BridgeHttpCodec.readAsciiLine(in);
            if (reqLine == null || reqLine.isEmpty()) return;
            String[] parts = reqLine.split(" ");
            if (parts.length < 2) {
                BridgeHttpCodec.sendJson(out, 400, "{\"ok\":false,\"error\":\"bad request\"}");
                return;
            }
            String method = parts[0].toUpperCase(Locale.US);
            String path = parts[1].contains("?") ? parts[1].substring(0, parts[1].indexOf('?')) : parts[1];
            Map<String, String> headers = new HashMap<>();
            String h;
            while ((h = BridgeHttpCodec.readAsciiLine(in)) != null && !h.isEmpty()) {
                int c = h.indexOf(':');
                if (c > 0) headers.put(h.substring(0, c).trim().toLowerCase(Locale.US), h.substring(c + 1).trim());
            }
            int len = 0;
            try {
                if (headers.containsKey("content-length")) len = Integer.parseInt(headers.get("content-length"));
            } catch (NumberFormatException ignored) {
            }
            String body = new String(
                    (len > 0 && len <= 2 * 1024 * 1024) ? BridgeHttpCodec.readFixed(in, len) : new byte[0],
                    StandardCharsets.UTF_8);
            if ("GET".equals(method) && "/health".equals(path)) {
                BridgeHttpCodec.sendJson(out, 200,
                        "{\"ok\":true,\"status\":\"ok\",\"version\":\"0.7.10\",\"port\":" + port + "}");
                return;
            }
            if (!BridgePolicy.constantTimeEquals(headers.get("authorization"), "Bearer " + authToken)) {
                BridgeHttpCodec.sendJson(out, 401, "{\"ok\":false,\"error\":\"unauthorized\"}");
                return;
            }
            if ("/mcp".equals(path)) {
                if ("GET".equals(method)) BridgeHttpCodec.sendJson(out, 405, "{\"ok\":false,\"error\":\"use POST\"}");
                else BridgeMcpRouter.handle(out, body, dispatcher);
            } else if (path.startsWith("/api/")) {
                BridgeRestRouter.handle(out, method, path, body, dispatcher);
            } else {
                BridgeHttpCodec.sendJson(out, 404, "{\"ok\":false,\"error\":\"not found\"}");
            }
        } catch (Exception ignored) {
        }
    }
}
