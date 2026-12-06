package com.ahmed.agyhub.mobile;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.ahmed.agyhub.mobile.browser.*;
import com.ahmed.agyhub.mobile.files.FileManagerController;
import com.ahmed.agyhub.mobile.ui.*;
import com.ahmed.agyhub.mobile.update.AppUpdateManager;
import java.lang.ref.WeakReference;

public class MainActivity extends Activity implements HubWebController.Host {
    private static volatile WeakReference<Activity> foregroundActivityRef = new WeakReference<>(null);
    public static Activity getForegroundActivity() { return foregroundActivityRef.get(); }

    private MainTabBar tabBar; private View mainContentFrame; private FirstRunSetupPane setupPane;
    private final FirstRunInstaller firstRunInstaller = new FirstRunInstaller();
    private HubWebController hubController; private InAppBrowserController browserController;
    private TerminalController terminalController; private FileManagerController filesController;
    private SettingsController settingsController; private HubBroadcastReceiver hubReceiver;
    private boolean hadAllFilesPermission = false;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); hadAllFilesPermission = PermissionRequester.hasAllFiles(this); buildUi();
        PermissionRequester.requestStartup(this);
        hubReceiver = new HubBroadcastReceiver(hubController, settingsController); hubReceiver.register(this);
        if (!LinuxEnv.isInstalled(this)) showFirstRunPrompt(); else enterMainWorkspace(false);
        settingsController.refreshState();
    }
    @Override protected void onResume() {
        super.onResume(); foregroundActivityRef = new WeakReference<>(this);
        boolean now = PermissionRequester.hasAllFiles(this);
        if (!hadAllFilesPermission && now) {
            hadAllFilesPermission = true; Toast.makeText(this, "تم تفعيل إذن الملفات، جاري إعادة التشغيل", Toast.LENGTH_SHORT).show();
            AppControlHelper.relaunch(this, terminalController); return;
        }
        hadAllFilesPermission = now; settingsController.refreshState(); filesController.refresh();
        if (setupPane.view.getVisibility() != View.VISIBLE) AppUpdateManager.checkSilentlyIfDue(this);
    }
    @Override protected void onPause() { if (foregroundActivityRef.get() == this) foregroundActivityRef = new WeakReference<>(null); super.onPause(); }
    private void buildUi() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiTheme.BG); root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setupPane = new FirstRunSetupPane(this, this::startInstall, () -> enterMainWorkspace(false));
        setupPane.view.setVisibility(View.GONE); root.addView(setupPane.view);
        FrameLayout content = new FrameLayout(this); content.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        mainContentFrame = content; hubController = new HubWebController(this, this);
        browserController = new InAppBrowserController(this);
        BrowserRegistry.register(browserController, () -> runOnUiThread(() -> selectTab(1)));
        terminalController = new TerminalController(this); filesController = new FileManagerController(this);
        MainSettingsHost sHost = new MainSettingsHost(this, terminalController, hubController, () -> selectTab(0));
        settingsController = new SettingsController(this, sHost); sHost.setSettingsController(settingsController);
        content.addView(hubController.getView()); content.addView(browserController.getView()); content.addView(terminalController.getView());
        content.addView(filesController.getView()); content.addView(settingsController.getView());
        root.addView(content); tabBar = new MainTabBar(this, this::selectTab, settingsController::showMainMenu);
        root.addView(tabBar.view); setContentView(root); selectTab(0);
    }
    private void showFirstRunPrompt() {
        setupPane.view.setVisibility(View.VISIBLE); tabBar.view.setVisibility(View.GONE); mainContentFrame.setVisibility(View.GONE);
        setupPane.resetPrompt(); SettingsDialogs.showFirstRunWelcomeDialog(this, this::startInstall, () -> enterMainWorkspace(false));
    }
    private void startInstall() { firstRunInstaller.start(this, setupPane, terminalController, hubController, () -> enterMainWorkspace(true)); }
    private void enterMainWorkspace(boolean restartService) {
        runOnUiThread(() -> {
            setupPane.view.setVisibility(View.GONE); tabBar.view.setVisibility(View.VISIBLE); mainContentFrame.setVisibility(View.VISIBLE);
            selectTab(0); AppControlHelper.startHubService(this, restartService);
            if (!restartService && HubService.isRunning() && HubService.activeUrl != null) hubController.loadHubIfNeeded(HubService.activeUrl, HubService.runningInDebian);
            settingsController.refreshState(); AppUpdateManager.checkSilentlyIfDue(this);
        });
    }
    private void selectTab(int idx) {
        View[] tabs = { hubController.getView(), browserController.getView(), terminalController.getView(), filesController.getView(), settingsController.getView() };
        for (int i = 0; i < tabs.length; i++) tabs[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
        tabBar.setSelected(idx); if (idx == 3) filesController.refresh(); else if (idx == 4) settingsController.refreshState();
    }
    @Override public void onRestartHubRequested() { AppControlHelper.startHubService(this, true); }
    @Override public void onRequestMicPermissionForWeb() { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PermissionRequester.REQ_MIC_FOR_WEB); }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] g) {
        super.onRequestPermissionsResult(code, p, g);
        if (code == PermissionRequester.REQ_MIC_FOR_WEB) hubController.onMicPermissionResult(g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED);
        settingsController.refreshState();
    }
    @Override public void onBackPressed() {
        if (setupPane.view.getVisibility() == View.VISIBLE || (hubController.getView().getVisibility() == View.VISIBLE && !hubController.canGoBack())) moveTaskToBack(true);
        else if (settingsController.getView().getVisibility() == View.VISIBLE && settingsController.handleBack()) return;
        else if (filesController.getView().getVisibility() == View.VISIBLE && filesController.handleBack()) return;
        else if (browserController.getView().getVisibility() == View.VISIBLE && browserController.canGoBack()) browserController.goBack();
        else if (hubController.getView().getVisibility() == View.VISIBLE && hubController.canGoBack()) hubController.goBack();
        else selectTab(0);
    }
    @Override protected void onDestroy() {
        terminalController.stopActiveCommand(); filesController.destroy(); try { unregisterReceiver(hubReceiver); } catch (IllegalArgumentException ignored) {}
        browserController.destroy(); hubController.destroy(); super.onDestroy();
    }
}
