package com.ahmed.agyhub.mobile;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.ahmed.agyhub.mobile.ui.HubWebController;
import com.ahmed.agyhub.mobile.ui.SettingsController;
import com.ahmed.agyhub.mobile.ui.SettingsDialogs;
import com.ahmed.agyhub.mobile.ui.TerminalController;
import com.ahmed.agyhub.mobile.ui.UiTheme;
import com.ahmed.agyhub.mobile.update.AppUpdateManager;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Thin top-level Activity coordinating the 3 UI controllers (Hub, Terminal, Settings),
 * First-Run setup flow, runtime permissions, and foreground reference for android_dialog.
 */
public class MainActivity extends Activity implements HubWebController.Host, SettingsController.Host {

    private static final int REQ_STARTUP_PERMS = 1001;
    private static final int REQ_MIC_FOR_WEB = 1002;
    private static final int REQ_STORAGE_LEGACY = 1003;
    private static final int REQ_LOCATION_PERM = 1004;
    private static final int REQ_CAMERA_PERM = 1005;

    private static volatile WeakReference<Activity> foregroundActivityRef = new WeakReference<>(null);

    public static Activity getForegroundActivity() {
        return foregroundActivityRef.get();
    }

    private View tabBar;
    private View mainContentFrame;
    private View setupPane;
    private ProgressBar setupProgressBar;
    private TextView setupStatusText;
    private Button setupRetryBtn;

    private Button tabHubBtn;
    private Button tabTermBtn;
    private Button tabSettingsBtn;

    private HubWebController hubController;
    private TerminalController terminalController;
    private SettingsController settingsController;

    private volatile boolean firstRunBusy = false;
    private boolean hadAllFilesPermission = false;
    private volatile String lastOpenedAuthUrl = null;

    private final BroadcastReceiver hubReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();
            if (HubService.ACTION_HUB_READY.equals(action)) {
                String url = intent.getStringExtra(HubService.EXTRA_URL);
                int port = intent.getIntExtra(HubService.EXTRA_PORT, -1);
                boolean linuxMode = intent.getBooleanExtra(HubService.EXTRA_LINUX_MODE, false);
                if (url == null && port > 0) url = "http://127.0.0.1:" + port + "/";
                if (url != null) hubController.loadHubIfNeeded(url, linuxMode);
                settingsController.refreshState();
            } else if (HubService.ACTION_HUB_ERROR.equals(action)) {
                String msg = intent.getStringExtra(HubService.EXTRA_MESSAGE);
                hubController.updateStatus("خطأ: " + (msg != null ? msg : "تعذر تشغيل الخادم"));
                settingsController.refreshState();
            } else if (HubService.ACTION_AUTH_URL.equals(action)) {
                String url = intent.getStringExtra(HubService.EXTRA_URL);
                if (url != null && !url.equals(lastOpenedAuthUrl)) {
                    lastOpenedAuthUrl = url;
                    hubController.openInCustomTab(url);
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hadAllFilesPermission = hasAllFilesPermission();
        buildUi();
        requestStartupPermissions();
        registerHubReceiver();

        if (!LinuxEnv.isInstalled(this)) {
            showFirstRunSetupAndPrompt();
        } else {
            enterMainWorkspace(false);
        }
        settingsController.refreshState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        foregroundActivityRef = new WeakReference<>(this);
        boolean nowHasAllFiles = hasAllFilesPermission();
        if (!hadAllFilesPermission && nowHasAllFiles) {
            hadAllFilesPermission = true;
            Toast.makeText(this, "تم تفعيل إذن الملفات، جاري إعادة التشغيل لتفعيل التخزين", Toast.LENGTH_SHORT).show();
            onRelaunchApp();
            return;
        }
        hadAllFilesPermission = nowHasAllFiles;
        settingsController.refreshState();
    }

    @Override
    protected void onPause() {
        Activity cur = foregroundActivityRef.get();
        if (cur == this) {
            foregroundActivityRef = new WeakReference<>(null);
        }
        super.onPause();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiTheme.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setupPane = buildFirstRunSetupPane();
        setupPane.setVisibility(View.GONE);
        root.addView(setupPane);

        FrameLayout content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        mainContentFrame = content;

        hubController = new HubWebController(this, this);
        terminalController = new TerminalController(this);
        settingsController = new SettingsController(this, this);

        content.addView(hubController.getView());
        content.addView(terminalController.getView());
        content.addView(settingsController.getView());
        root.addView(content);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(UiTheme.SURFACE);
        bar.setPadding(UiTheme.dp(this, 4), UiTheme.dp(this, 6), UiTheme.dp(this, 4), UiTheme.dp(this, 6));
        tabBar = bar;

        tabHubBtn = UiTheme.makeTabButton(this, "أنتي جرافيتي", "تبويب واجهة أنتي جرافيتي الرئيسية");
        tabTermBtn = UiTheme.makeTabButton(this, "التيرمينال", "تبويب تيرمينال لينكس وجلسات tmux");
        tabSettingsBtn = UiTheme.makeTabButton(this, "الإعدادات", "تبويب أقسام الإعدادات المنظمة");

        tabHubBtn.setOnClickListener(v -> selectTab(0));
        tabTermBtn.setOnClickListener(v -> selectTab(1));
        tabSettingsBtn.setOnClickListener(v -> {
            selectTab(2);
            settingsController.showMainMenu();
        });

        bar.addView(tabHubBtn);
        bar.addView(tabTermBtn);
        bar.addView(tabSettingsBtn);
        root.addView(bar);

        setContentView(root);
        selectTab(0);
    }

    private View buildFirstRunSetupPane() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setGravity(Gravity.CENTER_VERTICAL);
        pane.setPadding(UiTheme.dp(this, 20), UiTheme.dp(this, 24), UiTheme.dp(this, 20), UiTheme.dp(this, 24));

        TextView title = new TextView(this);
        title.setText("التجهيز السريع لـ Antigravity");
        title.setTextColor(UiTheme.ACCENT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        pane.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("نجهّز الآن النواة الخفيفة والأدوات الأساسية فقط لبدء سريع وبدون انتظار طويل (حوالي دقيقة واحدة).");
        subtitle.setTextColor(UiTheme.MUTED);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiTheme.dp(this, 10);
        subtitle.setLayoutParams(subLp);
        pane.addView(subtitle);

        setupProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        setupProgressBar.setMax(100);
        setupProgressBar.setProgress(0);
        setupProgressBar.setContentDescription("نسبة التجهيز: 0 بالمئة");
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(this, 18));
        pbLp.topMargin = UiTheme.dp(this, 16);
        setupProgressBar.setLayoutParams(pbLp);
        pane.addView(setupProgressBar);

        setupStatusText = new TextView(this);
        setupStatusText.setText("جاهز للبدء...");
        setupStatusText.setTextColor(UiTheme.TEXT);
        setupStatusText.setBackgroundColor(UiTheme.SURFACE);
        setupStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        setupStatusText.setPadding(UiTheme.dp(this, 14), UiTheme.dp(this, 14),
                UiTheme.dp(this, 14), UiTheme.dp(this, 14));
        setupStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = UiTheme.dp(this, 12);
        setupStatusText.setLayoutParams(stLp);
        pane.addView(setupStatusText);

        TextView waitGuide = new TextView(this);
        waitGuide.setText("ماذا ستحصل عليه بعد لحظات؟\n"
                + "• واجهة ذكاء اصطناعي كاملة متوافقة مع قارئ الشاشة والصوت.\n"
                + "• تيرمينال لينكس سطري تضغط على أي سطر فيه لنسخه مباشرة.\n"
                + "• جسر أندرويد (23 أداة) للتحكم الآمن في هاتفك.\n"
                + "• باقات اختيارية في الإعدادات (Node.js، الميديا و FFmpeg، المترجمات) تثبّتها وقت الحاجة فقط.");
        waitGuide.setTextColor(UiTheme.MUTED);
        waitGuide.setBackgroundColor(UiTheme.PANEL_BG);
        waitGuide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        waitGuide.setPadding(UiTheme.dp(this, 14), UiTheme.dp(this, 12),
                UiTheme.dp(this, 14), UiTheme.dp(this, 12));
        LinearLayout.LayoutParams wgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wgLp.topMargin = UiTheme.dp(this, 14);
        waitGuide.setLayoutParams(wgLp);
        pane.addView(waitGuide);

        setupRetryBtn = UiTheme.makeFullWidthButton(this, "إعادة محاولة التجهيز السريع", UiTheme.PRIMARY);
        setupRetryBtn.setVisibility(View.GONE);
        setupRetryBtn.setOnClickListener(v -> startAutoFirstRunInstall());
        pane.addView(setupRetryBtn);

        Button skipBtn = UiTheme.makeFullWidthButton(this, "تخطي الآن وفتح الوضع الأساسي بدون لينكس", UiTheme.BTN);
        skipBtn.setOnClickListener(v -> enterMainWorkspace(false));
        pane.addView(skipBtn);

        scroll.addView(pane);
        return scroll;
    }

    private void showFirstRunSetupAndPrompt() {
        setupPane.setVisibility(View.VISIBLE);
        tabBar.setVisibility(View.GONE);
        mainContentFrame.setVisibility(View.GONE);
        setupRetryBtn.setVisibility(View.GONE);
        setupProgressBar.setProgress(0);
        setupProgressBar.setContentDescription("نسبة التجهيز: 0 بالمئة");
        setupStatusText.setText("في انتظار موافقتك لبدء التجهيز السريع...");
        SettingsDialogs.showFirstRunWelcomeDialog(this, this::startAutoFirstRunInstall, () -> enterMainWorkspace(false));
    }

    private void startAutoFirstRunInstall() {
        if (firstRunBusy) return;
        firstRunBusy = true;
        runOnUiThread(() -> {
            setupRetryBtn.setVisibility(View.GONE);
            setupProgressBar.setProgress(2);
            setupProgressBar.setContentDescription("نسبة التجهيز: 2 بالمئة");
            setupStatusText.setText("بدأ التجهيز السريع الآن، سنبلغك فقط عند كل خطوة رئيسية...");
        });

        new Thread(() -> {
            try {
                LinuxEnv.installDebian(this, new LinuxEnv.ProgressListener() {
                    @Override
                    public void onProgress(int percent, String headline, boolean announce) {
                        runOnUiThread(() -> {
                            setupProgressBar.setProgress(percent);
                            setupProgressBar.setContentDescription("نسبة التجهيز: " + percent + " بالمئة");
                            if (announce) {
                                setupStatusText.setText(headline + " (" + percent + "%)");
                            }
                        });
                        terminalController.appendLine("[تجهيز " + percent + "%] " + headline);
                    }

                    @Override
                    public void onDetailLog(String rawLine) {
                        terminalController.appendLine(rawLine);
                    }
                });
                hubController.resetLoadedUrl();
                enterMainWorkspace(true);
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setupStatusText.setText("تعذر إكمال التجهيز: " + e.getMessage()
                            + "\nتأكد من الإنترنت والمساحة الفاضية ثم اضغط إعادة المحاولة.");
                    setupRetryBtn.setVisibility(View.VISIBLE);
                });
                terminalController.appendLine("[خطأ التهيئة] " + e.getMessage());
            } finally {
                firstRunBusy = false;
            }
        }, "agy-first-run-setup").start();
    }

    private void enterMainWorkspace(boolean restartService) {
        runOnUiThread(() -> {
            setupPane.setVisibility(View.GONE);
            tabBar.setVisibility(View.VISIBLE);
            mainContentFrame.setVisibility(View.VISIBLE);
            selectTab(0);
            startHubService(restartService);
            if (!restartService && HubService.isRunning() && HubService.activeUrl != null) {
                hubController.loadHubIfNeeded(HubService.activeUrl, HubService.runningInDebian);
            }
            settingsController.refreshState();
            AppUpdateManager.checkSilentlyIfDue(this);
        });
    }

    private void selectTab(int index) {
        hubController.getView().setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        terminalController.getView().setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        settingsController.getView().setVisibility(index == 2 ? View.VISIBLE : View.GONE);

        styleTabButton(tabHubBtn, index == 0);
        styleTabButton(tabTermBtn, index == 1);
        styleTabButton(tabSettingsBtn, index == 2);
        if (index == 2) settingsController.refreshState();
    }

    private void styleTabButton(Button btn, boolean selected) {
        btn.setSelected(selected);
        btn.setBackgroundColor(selected ? UiTheme.PRIMARY : UiTheme.BTN);
        btn.setTextColor(UiTheme.TEXT);
    }

    private void startHubService(boolean restart) {
        Intent serviceIntent = new Intent(this, HubService.class);
        if (restart) serviceIntent.setAction(HubService.ACTION_RESTART);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent);
        else startService(serviceIntent);
    }

    private void registerHubReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(HubService.ACTION_HUB_READY);
        filter.addAction(HubService.ACTION_HUB_ERROR);
        filter.addAction(HubService.ACTION_AUTH_URL);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(hubReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(hubReceiver, filter);
    }

    private void requestStartupPermissions() {
        List<String> needed = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) {
            requestPermissions(needed.toArray(new String[0]), REQ_STARTUP_PERMS);
        }
    }

    // --- HubWebController.Host ---
    @Override
    public void onRestartHubRequested() {
        startHubService(true);
    }

    @Override
    public void onRequestMicPermissionForWeb() {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC_FOR_WEB);
    }

    // --- SettingsController.Host ---
    @Override
    public void onAppendTerminalLine(String line) {
        terminalController.appendLine(line);
    }

    @Override
    public void onStopActiveTerminalCommand() {
        terminalController.stopActiveCommand();
    }

    @Override
    public void onRestartHub(boolean switchToHubTab) {
        hubController.resetLoadedUrl();
        startHubService(true);
        hubController.updateStatus("جاري إعادة تشغيل الخادم...");
        if (switchToHubTab) selectTab(0);
    }

    @Override
    public void onRelaunchApp() {
        terminalController.stopActiveCommand();
        stopService(new Intent(this, HubService.class));
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(launch);
        }
        finish();
        Runtime.getRuntime().exit(0);
    }

    @Override
    public void onStopAndExitApp() {
        terminalController.stopActiveCommand();
        stopService(new Intent(this, HubService.class));
        finish();
    }

    @Override
    public void onRequestMicPermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            settingsController.setLiveStatus("صلاحية الميكروفون ممنوحة بالفعل.");
            return;
        }
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_STARTUP_PERMS);
    }

    @Override
    public void onRequestLocationPermission() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            settingsController.setLiveStatus("صلاحية الموقع الجغرافي (GPS) ممنوحة بالفعل.");
            return;
        }
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        }, REQ_LOCATION_PERM);
    }

    @Override
    public void onRequestCameraPermission() {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            settingsController.setLiveStatus("صلاحية الكاميرا ممنوحة بالفعل.");
            return;
        }
        requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERM);
    }

    @Override
    public boolean hasAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (ActivityNotFoundException e) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (ActivityNotFoundException ignored) {
                    settingsController.setLiveStatus("تعذر فتح إعدادات صلاحية الملفات.");
                }
            }
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQ_STORAGE_LEGACY);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC_FOR_WEB) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            hubController.onMicPermissionResult(granted);
        }
        settingsController.refreshState();
    }

    @Override
    public void onBackPressed() {
        if (setupPane.getVisibility() == View.VISIBLE) {
            moveTaskToBack(true);
        } else if (settingsController.getView().getVisibility() == View.VISIBLE && settingsController.handleBack()) {
            return;
        } else if (hubController.getView().getVisibility() == View.VISIBLE && hubController.canGoBack()) {
            hubController.goBack();
        } else if (hubController.getView().getVisibility() != View.VISIBLE) {
            selectTab(0);
        } else {
            moveTaskToBack(true);
        }
    }

    @Override
    protected void onDestroy() {
        terminalController.stopActiveCommand();
        try {
            unregisterReceiver(hubReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        hubController.destroy();
        super.onDestroy();
    }
}
