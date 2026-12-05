package com.ahmed.agyhub.mobile.bridge;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;

public final class BridgeMcpRouter {

    private BridgeMcpRouter() {
    }

    public static void handle(OutputStream out, String bodyStr, BridgeToolDispatcher dispatcher) throws IOException {
        try {
            JSONObject req = new JSONObject(bodyStr);
            Object id = req.has("id") ? req.get("id") : null;
            String method = req.optString("method", "");

            if ("notifications/initialized".equals(method) || "notifications/cancelled".equals(method)) {
                BridgeHttpCodec.sendRaw(out, 202, "Accepted", "application/json", new byte[0]);
                return;
            }
            JSONObject resp = new JSONObject().put("jsonrpc", "2.0");
            if (id != null) resp.put("id", id);

            if ("initialize".equals(method)) {
                JSONObject info = new JSONObject().put("name", "android-bridge").put("version", "0.7.10");
                JSONObject result = new JSONObject().put("protocolVersion", "2024-11-05")
                        .put("capabilities", new JSONObject().put("tools", new JSONObject()))
                        .put("serverInfo", info);
                resp.put("result", result);
                BridgeHttpCodec.sendJson(out, 200, resp.toString());
                return;
            }
            if ("ping".equals(method)) {
                resp.put("result", new JSONObject());
                BridgeHttpCodec.sendJson(out, 200, resp.toString());
                return;
            }
            if ("tools/list".equals(method)) {
                resp.put("result", new JSONObject().put("tools", dispatcher.buildSchemas()));
                BridgeHttpCodec.sendJson(out, 200, resp.toString());
                return;
            }
            if ("tools/call".equals(method)) {
                JSONObject params = req.optJSONObject("params");
                String toolName = params != null ? params.optString("name", "") : "";
                JSONObject args = params != null ? params.optJSONObject("arguments") : null;
                if (args == null) args = new JSONObject();
                JSONObject callOut = dispatcher.invoke(toolName, args);
                boolean isErr = callOut.optBoolean("_isError", false);
                callOut.remove("_isError");
                JSONArray content = new JSONArray().put(new JSONObject().put("type", "text").put("text", callOut.toString(2)));
                resp.put("result", new JSONObject().put("content", content).put("isError", isErr));
                BridgeHttpCodec.sendJson(out, 200, resp.toString());
                return;
            }
            resp.put("error", new JSONObject().put("code", -32601).put("message", "Method not found: " + method));
            BridgeHttpCodec.sendJson(out, 200, resp.toString());
        } catch (JSONException e) {
            BridgeHttpCodec.sendJson(out, 400, "{\"jsonrpc\":\"2.0\",\"error\":{\"code\":-32700,\"message\":\"Invalid JSON\"}}");
        }
    }
}
