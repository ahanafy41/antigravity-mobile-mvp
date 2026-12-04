package com.ahmed.agyhub.mobile.bridge;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class HardwareSchemas {

    private HardwareSchemas() {
    }

    public static void append(JSONArray tools) throws JSONException {
        JSONObject torchProps = new JSONObject();
        torchProps.put("enabled", new JSONObject().put("type", "boolean").put("description", "true to turn flashlight ON, false to turn OFF"));
        tools.put(BridgeJson.makeToolSchema("android_torch",
                "Turn the Android camera flashlight (torch) on or off.", torchProps, new JSONArray().put("enabled")));

        JSONObject vibProps = new JSONObject();
        vibProps.put("duration_ms", new JSONObject().put("type", "integer").put("description", "Vibration duration in ms (10..10000, default 300)"));
        vibProps.put("pattern", new JSONObject().put("type", "array").put("items", new JSONObject().put("type", "integer"))
                .put("description", "Optional vibration timing pattern in ms"));
        tools.put(BridgeJson.makeToolSchema("android_vibrate",
                "Vibrate the Android device for a duration or custom timing pattern.", vibProps, new JSONArray()));

        JSONObject locProps = new JSONObject();
        locProps.put("provider", new JSONObject().put("type", "string").put("description", "auto (default), gps, or network"));
        locProps.put("timeout_ms", new JSONObject().put("type", "integer").put("description", "Timeout in ms (2000..30000, default 10000)"));
        locProps.put("allow_cached", new JSONObject().put("type", "boolean").put("description", "Fall back to last known location (default true)"));
        tools.put(BridgeJson.makeToolSchema("android_location",
                "Get current GPS/network location (latitude, longitude, accuracy, altitude).", locProps, new JSONArray()));

        JSONObject volProps = new JSONObject();
        volProps.put("stream", new JSONObject().put("type", "string").put("description", "all, media, ring, alarm, or notification"));
        volProps.put("level", new JSONObject().put("type", "integer").put("description", "Optional raw volume level (0..max)"));
        volProps.put("percent", new JSONObject().put("type", "integer").put("description", "Optional volume percentage (0..100)"));
        tools.put(BridgeJson.makeToolSchema("android_volume",
                "Read or set Android audio stream volume (media, ring, alarm, notification).", volProps, new JSONArray()));

        JSONObject ttsProps = new JSONObject();
        ttsProps.put("text", new JSONObject().put("type", "string").put("description", "Text to speak aloud via Android TextToSpeech"));
        ttsProps.put("lang", new JSONObject().put("type", "string").put("description", "auto (default), ar, en, ar-EG, en-US"));
        ttsProps.put("rate", new JSONObject().put("type", "number").put("description", "Speech rate 0.5..2.0 (default 1.0)"));
        ttsProps.put("pitch", new JSONObject().put("type", "number").put("description", "Speech pitch 0.5..2.0 (default 1.0)"));
        ttsProps.put("queue", new JSONObject().put("type", "string").put("description", "flush (default) or add"));
        tools.put(BridgeJson.makeToolSchema("android_tts_speak",
                "Speak Arabic or English text aloud using Android TextToSpeech.", ttsProps, new JSONArray().put("text")));

        JSONObject wlProps = new JSONObject();
        wlProps.put("enabled", new JSONObject().put("type", "boolean").put("description", "Optional true/false; omit to read current state"));
        tools.put(BridgeJson.makeToolSchema("android_wakelock",
                "Enable, disable, or inspect the Android PARTIAL_WAKE_LOCK state.", wlProps, new JSONArray()));

        JSONObject toastProps = new JSONObject();
        toastProps.put("message", new JSONObject().put("type", "string").put("description", "Short Toast message"));
        toastProps.put("long_duration", new JSONObject().put("type", "boolean").put("description", "Use LENGTH_LONG (default false)"));
        tools.put(BridgeJson.makeToolSchema("android_toast",
                "Display a quick Android Toast popup message on screen.", toastProps, new JSONArray().put("message")));
    }
}
