package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;

public final class MainSettingsHost implements SettingsController.Host {
    public interface TabSwitcher {
        void switchToHub();
    }

    private final Activity activity;
    private final TerminalController terminal;
    private final HubWebController hub;
    private final TabSwitcher tabSwitcher;
    private SettingsController settings;

    public MainSettingsHost(Activity a, TerminalController t, HubWebController h, TabSwitcher ts) {
        this.activity = a; this.terminal = t; this.hub = h; this.tabSwitcher = ts;
    }

    public void setSettingsController(SettingsController s) { this.settings = s; }

    @Override public void onAppendTerminalLine(String line) { terminal.appendLine(line); }
    @Override public void onStopActiveTerminalCommand() { terminal.stopActiveCommand(); }
    @Override public void onRestartHub(boolean switchTab) {
        hub.resetLoadedUrl(); AppControlHelper.startHubService(activity, true);
        hub.updateStatus("جاري إعادة تشغيل الخادم..."); if (switchTab) tabSwitcher.switchToHub();
    }
    @Override public void onRelaunchApp() { AppControlHelper.relaunch(activity, terminal); }
    @Override public void onStopAndExitApp() { AppControlHelper.stopAndExit(activity, terminal); }
    @Override public void onRequestMicPermission() { PermissionRequester.requestMic(activity, settings); }
    @Override public void onRequestLocationPermission() { PermissionRequester.requestLocation(activity, settings); }
    @Override public void onRequestCameraPermission() { PermissionRequester.requestCamera(activity, settings); }
    @Override public boolean hasAllFilesPermission() { return PermissionRequester.hasAllFiles(activity); }
    @Override public void onRequestAllFilesPermission() { PermissionRequester.requestAllFiles(activity, settings); }
    @Override public void onHubDesktopModeChanged(boolean enabled) { hub.applyDesktopWebMode(enabled); }
}
