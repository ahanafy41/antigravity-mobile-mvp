package com.ahmed.agyhub.mobile.bridge;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class Phase2Schemas {

    private Phase2Schemas() {
    }

    public static void append(JSONArray tools) throws JSONException {
        tools.put(BridgeJson.makeToolSchema("android_sensor_list",
                "List all available hardware sensors on the Android device.", new JSONObject(), new JSONArray()));

        JSONObject sensorReadProps = new JSONObject();
        sensorReadProps.put("sensor", new JSONObject().put("type", "string")
                .put("description", "accelerometer, gyroscope, light, proximity, magnetic_field, pressure, gravity, rotation_vector, or numeric type"));
        sensorReadProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (500..10000, default 3000)"));
        tools.put(BridgeJson.makeToolSchema("android_sensor_read",
                "Read an instantaneous value from an Android hardware sensor.", sensorReadProps, new JSONArray().put("sensor")));

        JSONObject micProps = new JSONObject();
        micProps.put("action", new JSONObject().put("type", "string").put("description", "start, stop, or status"));
        micProps.put("output_path", new JSONObject().put("type", "string").put("description", "Optional .m4a output path"));
        micProps.put("max_duration_sec", new JSONObject().put("type", "integer").put("description", "Max duration in seconds (5..3600, default 300)"));
        tools.put(BridgeJson.makeToolSchema("android_mic_record",
                "Start, stop, or inspect microphone audio recording (.m4a).", micProps, new JSONArray().put("action")));

        JSONObject brightProps = new JSONObject();
        brightProps.put("level", new JSONObject().put("type", "integer").put("description", "Optional raw brightness 0..255"));
        brightProps.put("percent", new JSONObject().put("type", "integer").put("description", "Optional brightness percentage 0..100"));
        brightProps.put("mode", new JSONObject().put("type", "string").put("description", "Optional mode: manual or auto"));
        tools.put(BridgeJson.makeToolSchema("android_brightness",
                "Read or set Android screen brightness or auto/manual mode.", brightProps, new JSONArray()));

        JSONObject camProps = new JSONObject();
        camProps.put("facing", new JSONObject().put("type", "string").put("description", "back (default) or front"));
        camProps.put("output_path", new JSONObject().put("type", "string").put("description", "Optional .jpg output path"));
        camProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (3000..25000, default 12000)"));
        tools.put(BridgeJson.makeToolSchema("android_camera_photo",
                "Capture an upright, auto-exposed still JPEG photo using Android Camera2.", camProps, new JSONArray()));
    }
}
