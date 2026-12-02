package com.ahmed.agyhub.mobile.bridge;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Shared JSON response and MCP tool-schema builders for all Android Bridge modules.
 */
public final class BridgeJson {

    private BridgeJson() {}

    public static JSONObject ok() throws JSONException {
        return new JSONObject().put("ok", true);
    }

    public static JSONObject err(String message) throws JSONException {
        return new JSONObject()
                .put("_isError", true)
                .put("ok", false)
                .put("error", message);
    }

    public static JSONObject permissionRequired(String permission) throws JSONException {
        return new JSONObject()
                .put("_isError", true)
                .put("ok", false)
                .put("error", "permission_required")
                .put("permission", permission);
    }

    public static JSONObject makeToolSchema(String name, String description,
                                            JSONObject properties, JSONArray required)
            throws JSONException {
        JSONObject schema = new JSONObject();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (required != null && required.length() > 0) {
            schema.put("required", required);
        }
        JSONObject tool = new JSONObject();
        tool.put("name", name);
        tool.put("description", description);
        tool.put("inputSchema", schema);
        return tool;
    }
}
