package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;
import com.ahmed.agyhub.mobile.browser.BrowserBridgeTools;
import com.ahmed.agyhub.mobile.browser.BrowserToolSchemas;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class BridgeToolDispatcher {

    private final BatteryNetworkTools batteryNet;
    private final ClipboardTools clipboard;
    private final NotifyIntentTools notifyIntent;
    private final TorchVibrateTools torchVibrate;
    private final LocationTool location;
    private final VolumeToastTools volumeToast;
    private final TtsTool tts;
    private final SensorTools sensors;
    private final MicRecorderTool mic;
    private final BrightnessTool brightness;
    private final Camera2PhotoTool camera;
    private final WifiTools wifi;
    private final DialogTool dialog;
    private final AppLauncherTools apps;
    private final BrowserBridgeTools browser;

    public BridgeToolDispatcher(Context ctx) {
        Context app = ctx.getApplicationContext();
        this.batteryNet = new BatteryNetworkTools(app);
        this.clipboard = new ClipboardTools(app);
        this.notifyIntent = new NotifyIntentTools(app);
        this.torchVibrate = new TorchVibrateTools(app);
        this.location = new LocationTool(app);
        this.volumeToast = new VolumeToastTools(app);
        this.tts = new TtsTool(app);
        this.sensors = new SensorTools(app);
        this.mic = new MicRecorderTool(app);
        this.brightness = new BrightnessTool(app);
        this.camera = new Camera2PhotoTool(app);
        this.wifi = new WifiTools(app);
        this.dialog = new DialogTool(app);
        this.apps = new AppLauncherTools(app);
        this.browser = new BrowserBridgeTools(app);
    }

    public void shutdown() {
        tts.shutdown();
        mic.shutdown();
    }

    public JSONObject invoke(String name, JSONObject args) throws JSONException {
        if (name != null && name.startsWith("android_browser_")) return browser.invoke(name, args);
        switch (name) {
            case "android_battery_status": return batteryNet.getBatteryStatus();
            case "android_network_status": return batteryNet.getNetworkStatus();
            case "android_clipboard_read": return clipboard.readClipboard();
            case "android_clipboard_write": return clipboard.writeClipboard(args.optString("text", ""));
            case "android_notify":
                return notifyIntent.sendLocalNotification(
                        args.optString("title", "Antigravity"), args.optString("message", ""));
            case "android_open_intent": return notifyIntent.openSafeIntent(args.optString("target", ""));
            case "android_torch": return torchVibrate.setTorch(args);
            case "android_vibrate": return torchVibrate.vibrate(args);
            case "android_location": return location.getLocation(args);
            case "android_volume": return volumeToast.handleVolume(args);
            case "android_tts_speak": return tts.speakTts(args);
            case "android_wakelock": return volumeToast.handleWakeLock(args);
            case "android_toast": return volumeToast.showToast(args);
            case "android_sensor_list": return sensors.listSensors();
            case "android_sensor_read": return sensors.readSensor(args);
            case "android_mic_record": return mic.handleMicRecord(args);
            case "android_brightness": return brightness.handleBrightness(args);
            case "android_camera_photo": return camera.capturePhoto(args);
            case "android_wifi_info": return wifi.getWifiInfo();
            case "android_wifi_scan": return wifi.scanWifi();
            case "android_dialog": return dialog.showDialog(args);
            case "android_apps_list": return apps.listApps(args);
            case "android_app_launch": return apps.launchApp(args);
            default: return BridgeJson.err("Unknown tool: " + name);
        }
    }

    public JSONArray buildSchemas() throws JSONException {
        JSONArray tools = new JSONArray();
        CoreToolSchemas.append(tools);
        HardwareSchemas.append(tools);
        Phase2Schemas.append(tools);
        Phase3Schemas.append(tools);
        BrowserToolSchemas.append(tools);
        return tools;
    }
}
