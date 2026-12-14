package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class SettingsController {

    public interface Host {
        void onAppendTerminalLine(String line);
        void onStopActiveTerminalCommand();
        void onRestartHub(boolean switchToHubTab);
        void onRelaunchApp();
        void onStopAndExitApp();
        void onRequestMicPermission();
        void onRequestLocationPermission();
        void onRequestCameraPermission();
        void onRequestAllFilesPermission();
        boolean hasAllFilesPermission();
        void onHubDesktopModeChanged(boolean enabled);
    }

    private final Activity activity;
    private final Host host;
    private final View rootView;
    private final View[] screens = new View[7];
    private int currentScreen = 0;
    private final TextView liveStatusText;
    private final SettingsMenuScreen menuScreen;
    private final SettingsBridgeScreen bridgeScreen;
    private final SettingsPermsScreen permsScreen;
    private final SettingsServerScreen serverScreen;
    private final PluginsScreenController pluginsController;

    public SettingsController(Activity activity, Host host) {
        this.activity = activity; this.host = host;
        LinearLayout wrapper = new LinearLayout(activity);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        liveStatusText = new TextView(activity);
        liveStatusText.setText("الإعدادات");
        liveStatusText.setTextColor(UiTheme.ACCENT); liveStatusText.setBackgroundColor(UiTheme.PANEL_BG);
        liveStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        liveStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        liveStatusText.setPadding(UiTheme.dp(activity, 12), UiTheme.dp(activity, 8), UiTheme.dp(activity, 12), UiTheme.dp(activity, 8));
        wrapper.addView(liveStatusText);

        FrameLayout stack = new FrameLayout(activity);
        stack.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        SettingsActionRunner runner = new SettingsActionRunner(activity, host, this::setLiveStatus, this::refreshState);
        pluginsController = new PluginsScreenController(activity, new PluginsScreenController.Host() {
            @Override public void onLiveStatus(String m) { setLiveStatus(m); }
            @Override public void onBackToSettingsMenu() { showScreen(0); }
            @Override public void onRestartHubRequested() { host.onRestartHub(true); }
        });
        menuScreen = new SettingsMenuScreen(activity, new SettingsMenuScreen.Nav() {
            @Override public void openScreen(int idx) { showScreen(idx); }
            @Override public void openPlugins() { pluginsController.refreshList(); showScreen(6); }
        });
        bridgeScreen = new SettingsBridgeScreen(activity, () -> showScreen(0), this::setLiveStatus, this::refreshState);
        permsScreen = new SettingsPermsScreen(activity, () -> showScreen(0), host, this::setLiveStatus, this::refreshState);
        serverScreen = new SettingsServerScreen(activity, () -> showScreen(0), host, this::setLiveStatus, this::refreshState);
        screens[0] = menuScreen.view;
        screens[1] = new SettingsLinuxScreen(activity, () -> showScreen(0), runner, this::setLiveStatus).view;
        screens[2] = bridgeScreen.view;
        screens[3] = new SettingsRemoteScreen(activity, () -> showScreen(0), this::setLiveStatus, () -> host.onRestartHub(false)).view;
        screens[4] = permsScreen.view; screens[5] = serverScreen.view; screens[6] = pluginsController.getView();
        for (View s : screens) stack.addView(s);
        wrapper.addView(stack);
        showScreen(0);
        this.rootView = wrapper;
    }

    public View getView() { return rootView; }
    public void showMainMenu() { showScreen(0); }
    public boolean handleBack() { if (currentScreen != 0) { showScreen(0); return true; } return false; }
    public void setLiveStatus(String text) { activity.runOnUiThread(() -> liveStatusText.setText(text)); }
    private void showScreen(int idx) {
        currentScreen = idx;
        for (int i = 0; i < screens.length; i++) if (screens[i] != null) screens[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
        refreshState();
    }

    public void refreshState() {
        activity.runOnUiThread(() -> {
            SettingsSummaryUpdater.update(activity, menuScreen.summaryText);
            bridgeScreen.refresh(activity); permsScreen.refresh(activity, host); serverScreen.refresh(activity);
        });
    }
}
