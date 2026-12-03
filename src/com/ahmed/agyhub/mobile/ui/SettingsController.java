package com.ahmed.agyhub.mobile.ui;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.LinuxEnv;
import com.ahmed.agyhub.mobile.bridge.AndroidBridgeServer;
import com.ahmed.agyhub.mobile.update.AppUpdateManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Controller for Tab 2 (Multi-screen Settings: Menu + 5 focused sub-screens + Self-Diagnostic Suite).
 */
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
    }

    private static final int SCREEN_MENU = 0;
    private static final int SCREEN_LINUX = 1;
    private static final int SCREEN_BRIDGE = 2;
    private static final int SCREEN_REMOTE = 3;
    private static final int SCREEN_PERMS = 4;
    private static final int SCREEN_SERVER = 5;
    private static final int SCREEN_PLUGINS = 6;

    private final Activity activity;
    private final Host host;
    private final View rootView;
    private final View[] screens = new View[7];
    private int currentScreen = SCREEN_MENU;
    private volatile boolean envTaskBusy = false;
    private PluginsScreenController pluginsScreenController;

    private TextView envLiveStatusText;
    private TextView envSummaryText;
    private TextView linuxOutputText;
    private TextView bridgeOutputText;
    private TextView remoteOutputText;
    private TextView permsOutputText;
    private TextView serverLogText;

    private Button wakeLockBtn;
    private Button bridgeBatteryBtn;
    private Button bridgeNetworkBtn;
    private Button bridgeClipboardBtn;
    private Button bridgeNotifyBtn;
    private Button bridgeIntentsBtn;
    private Button bridgeHardwareBtn;
    private Button bridgeWifiBtn;
    private Button bridgeDialogBtn;
    private Button bridgeAppsBtn;

    private Button micPermBtn;
    private Button locPermBtn;
    private Button camPermBtn;
    private Button writeSettingsPermBtn;
    private Button storagePermBtn;
    private Button batteryPermBtn;
    private Button autoUpdateToggleBtn;
    private Button updateTokenBtn;

    public SettingsController(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;

        LinearLayout wrapper = new LinearLayout(activity);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        envLiveStatusText = new TextView(activity);
        envLiveStatusText.setText("الإعدادات جاهزة. اختر القسم المطلوب.");
        envLiveStatusText.setTextColor(UiTheme.ACCENT);
        envLiveStatusText.setBackgroundColor(UiTheme.PANEL_BG);
        envLiveStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        envLiveStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        envLiveStatusText.setPadding(UiTheme.dp(activity, 12), UiTheme.dp(activity, 8),
                UiTheme.dp(activity, 12), UiTheme.dp(activity, 8));
        wrapper.addView(envLiveStatusText);

        FrameLayout stack = new FrameLayout(activity);
        stack.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        screens[SCREEN_MENU] = buildMenuScreen();
        screens[SCREEN_LINUX] = buildLinuxScreen();
        screens[SCREEN_BRIDGE] = buildBridgeScreen();
        screens[SCREEN_REMOTE] = buildRemoteScreen();
        screens[SCREEN_PERMS] = buildPermsScreen();
        screens[SCREEN_SERVER] = buildServerScreen();
        pluginsScreenController = new PluginsScreenController(activity, new PluginsScreenController.Host() {
            @Override
            public void onLiveStatus(String message) {
                setLiveStatus(message);
            }

            @Override
            public void onBackToSettingsMenu() {
                showScreen(SCREEN_MENU);
            }

            @Override
            public void onRestartHubRequested() {
                host.onRestartHub(true);
            }
        });
        screens[SCREEN_PLUGINS] = pluginsScreenController.getView();

        for (View s : screens) stack.addView(s);
        wrapper.addView(stack);
        showScreen(SCREEN_MENU);
        this.rootView = wrapper;
    }

    public View getView() {
        return rootView;
    }

    public void showMainMenu() {
        showScreen(SCREEN_MENU);
    }

    public boolean handleBack() {
        if (currentScreen != SCREEN_MENU) {
            showScreen(SCREEN_MENU);
            return true;
        }
        return false;
    }

    public void setLiveStatus(String text) {
        activity.runOnUiThread(() -> envLiveStatusText.setText(text));
    }

    private void showScreen(int idx) {
        currentScreen = idx;
        for (int i = 0; i < screens.length; i++) {
            if (screens[i] != null) {
                screens[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            }
        }
        refreshState();
    }

    private View makeSubHeader(String title) {
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع إلى قائمة الإعدادات", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> showScreen(SCREEN_MENU));
        header.addView(backBtn);
        header.addView(UiTheme.makeSectionHeading(activity, title));
        return header;
    }

    private View buildMenuScreen() {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        col.addView(UiTheme.makeSectionHeading(activity, "أقسام الإعدادات"));

        envSummaryText = new TextView(activity);
        envSummaryText.setTextColor(UiTheme.MUTED);
        envSummaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        envSummaryText.setPadding(UiTheme.dp(activity, 4), UiTheme.dp(activity, 4),
                UiTheme.dp(activity, 4), UiTheme.dp(activity, 10));
        col.addView(envSummaryText);

        Button b1 = UiTheme.makeMenuCategoryButton(activity, "1. بيئة لينكس وحزمة المطورين (13 أداة)");
        b1.setOnClickListener(v -> showScreen(SCREEN_LINUX));
        col.addView(b1);

        Button b2 = UiTheme.makeMenuCategoryButton(activity, "2. جسر أندرويد (23 أداة MCP + تشخيص ذاتي)");
        b2.setOnClickListener(v -> showScreen(SCREEN_BRIDGE));
        col.addView(b2);

        Button b3 = UiTheme.makeMenuCategoryButton(activity, "3. الربط السحابي (Remote MCP و SSH / VPS)");
        b3.setOnClickListener(v -> showScreen(SCREEN_REMOTE));
        col.addView(b3);

        Button b4 = UiTheme.makeMenuCategoryButton(activity, "4. الصلاحيات والطاقة (WakeLock، الموقع، الكاميرا، الملفات)");
        b4.setOnClickListener(v -> showScreen(SCREEN_PERMS));
        col.addView(b4);

        Button b5 = UiTheme.makeMenuCategoryButton(activity, "5. التحكم في الخادم والسجلات والتحديث (OTA)");
        b5.setOnClickListener(v -> showScreen(SCREEN_SERVER));
        col.addView(b5);

        Button b6 = UiTheme.makeMenuCategoryButton(activity, "6. متجر إضافات أندرويد (17 إضافة ARM64)");
        b6.setOnClickListener(v -> {
            pluginsScreenController.refreshList();
            showScreen(SCREEN_PLUGINS);
        });
        col.addView(b6);

        scroll.addView(col);
        return scroll;
    }

    private View buildLinuxScreen() {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        col.addView(makeSubHeader("بيئة لينكس والباقات الاختيارية"));

        Button checkBtn = UiTheme.makeFullWidthButton(activity, "فحص حالة الأدوات المثبتة + agy-android", UiTheme.PRIMARY);
        checkBtn.setOnClickListener(v -> {
            setLiveStatus("جاري فحص حالة الأدوات المثبتة...");
            new Thread(() -> {
                String report = LinuxEnv.checkCoreToolkit(activity);
                setLiveStatus("اكتمل فحص الأدوات.");
                activity.runOnUiThread(() -> linuxOutputText.setText(report));
            }, "agy-check-toolkit").start();
        });
        col.addView(checkBtn);

        col.addView(UiTheme.makeSectionHeading(activity, "الباقات الاختيارية (تُثبّت عند الحاجة)"));

        Button nodePackBtn = UiTheme.makeFullWidthButton(activity, "تثبيت باقة الويب (Node.js و npm)", UiTheme.SUCCESS);
        nodePackBtn.setOnClickListener(v -> runQuickLinuxTool(
                "تثبيت باقة Node.js و npm",
                LinuxEnv.buildNodePackInstallCommand(),
                linuxOutputText));
        col.addView(nodePackBtn);

        Button mediaPackBtn = UiTheme.makeFullWidthButton(activity,
                "تثبيت باقة الميديا و Python (pip و venv و FFmpeg و yt-dlp)", UiTheme.SUCCESS);
        mediaPackBtn.setOnClickListener(v -> runQuickLinuxTool(
                "تثبيت باقة الميديا و Python",
                LinuxEnv.buildMediaPythonPackInstallCommand(),
                linuxOutputText));
        col.addView(mediaPackBtn);

        Button buildPackBtn = UiTheme.makeFullWidthButton(activity,
                "تثبيت باقة المترجمات وقواعد البيانات (GCC/Make و SQLite3)", UiTheme.SUCCESS);
        buildPackBtn.setOnClickListener(v -> runQuickLinuxTool(
                "تثبيت باقة المترجمات وقواعد البيانات",
                LinuxEnv.buildBuildDbPackInstallCommand(),
                linuxOutputText));
        col.addView(buildPackBtn);

        Button completeBtn = UiTheme.makeFullWidthButton(activity, "تثبيت جميع الأدوات الـ 13 دفعة واحدة", UiTheme.BTN);
        completeBtn.setOnClickListener(v -> runQuickLinuxTool(
                "استكمال جميع الأدوات الـ 13",
                LinuxEnv.buildFullToolkitInstallCommand() + " && echo 'اكتمل تثبيت جميع الأدوات الـ 13.'",
                linuxOutputText));
        col.addView(completeBtn);

        col.addView(UiTheme.makeSectionHeading(activity, "صيانة بيئة Debian"));

        Button cleanBtn = UiTheme.makeFullWidthButton(activity, "تنظيف كاش apt و pip لتوفير المساحة", UiTheme.BTN);
        cleanBtn.setOnClickListener(v -> runQuickLinuxTool(
                "تنظيف الكاش",
                "apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip && echo 'تم تنظيف الكاش بنجاح.'",
                linuxOutputText));
        col.addView(cleanBtn);

        Button reinstallBtn = UiTheme.makeFullWidthButton(activity, "إعادة التجهيز السريع لـ Debian من الصفر", UiTheme.BTN);
        reinstallBtn.setOnClickListener(v -> startManualDebianReinstallTask());
        col.addView(reinstallBtn);

        Button deleteBtn = UiTheme.makeFullWidthButton(activity, "حذف بيئة Debian (مع الحفاظ على حسابك ومفاتيح SSH)", UiTheme.DANGER);
        deleteBtn.setOnClickListener(v -> startDeleteDebianTask());
        col.addView(deleteBtn);

        linuxOutputText = UiTheme.makeOutputBox(activity, "نتيجة فحص الأدوات أو تثبيت الباقات ستظهر هنا.");
        col.addView(linuxOutputText);
        scroll.addView(col);
        return scroll;
    }

    private View buildBridgeScreen() {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        col.addView(makeSubHeader("جسر أندرويد الرسمي (23 أداة MCP)"));

        bridgeBatteryBtn = UiTheme.makeFullWidthButton(activity, "البطارية", UiTheme.BTN);
        bridgeBatteryBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_BATTERY, "قراءة البطارية"));
        col.addView(bridgeBatteryBtn);

        bridgeNetworkBtn = UiTheme.makeFullWidthButton(activity, "الشبكة", UiTheme.BTN);
        bridgeNetworkBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_NETWORK, "قراءة الشبكة"));
        col.addView(bridgeNetworkBtn);

        bridgeClipboardBtn = UiTheme.makeFullWidthButton(activity, "الحافظة", UiTheme.BTN);
        bridgeClipboardBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_CLIPBOARD, "الحافظة"));
        col.addView(bridgeClipboardBtn);

        bridgeNotifyBtn = UiTheme.makeFullWidthButton(activity, "الإشعارات المحلية", UiTheme.BTN);
        bridgeNotifyBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_NOTIFY, "الإشعارات المحلية"));
        col.addView(bridgeNotifyBtn);

        bridgeIntentsBtn = UiTheme.makeFullWidthButton(activity, "فتح الروابط والملفات (Intents)", UiTheme.BTN);
        bridgeIntentsBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_INTENTS, "فتح الروابط والملفات"));
        col.addView(bridgeIntentsBtn);

        bridgeHardwareBtn = UiTheme.makeFullWidthButton(activity, "الهاردوير والصوت والموقع والكاميرا والحساسات", UiTheme.BTN);
        bridgeHardwareBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_HARDWARE, "الهاردوير والصوت والموقع"));
        col.addView(bridgeHardwareBtn);

        bridgeWifiBtn = UiTheme.makeFullWidthButton(activity, "أدوات الواي فاي (معلومات ومسح الشبكات)", UiTheme.BTN);
        bridgeWifiBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_WIFI, "أدوات الواي فاي"));
        col.addView(bridgeWifiBtn);

        bridgeDialogBtn = UiTheme.makeFullWidthButton(activity, "مربعات الحوار التفاعلية للوكيل (android_dialog)", UiTheme.BTN);
        bridgeDialogBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_DIALOG, "مربعات الحوار التفاعلية"));
        col.addView(bridgeDialogBtn);

        bridgeAppsBtn = UiTheme.makeFullWidthButton(activity, "قائمة التطبيقات وتشغيلها (apps_list / app_launch)", UiTheme.BTN);
        bridgeAppsBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_APPS, "إدارة وتشغيل التطبيقات"));
        col.addView(bridgeAppsBtn);

        Button diagBtn = UiTheme.makeFullWidthButton(activity,
                "تشغيل التشخيص الذاتي الكامل (HTTP MCP + 23 أداة + أمان التوكن)", UiTheme.SUCCESS);
        diagBtn.setOnClickListener(v -> runSelfDiagnostics());
        col.addView(diagBtn);

        bridgeOutputText = UiTheme.makeOutputBox(activity, "نتيجة التشخيص الذاتي لجسر أندرويد ستظهر هنا.");
        col.addView(bridgeOutputText);
        scroll.addView(col);
        return scroll;
    }

    private View buildRemoteScreen() {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        col.addView(makeSubHeader("الربط السحابي (Remote MCP و SSH / VPS)"));

        Button addMcpBtn = UiTheme.makeFullWidthButton(activity, "إضافة سيرفر Remote MCP (HTTP)", UiTheme.PRIMARY);
        addMcpBtn.setOnClickListener(v -> SettingsDialogs.showAddRemoteMcpDialog(
                activity, this::setLiveStatus, () -> host.onRestartHub(false)));
        col.addView(addMcpBtn);

        Button listMcpBtn = UiTheme.makeFullWidthButton(activity, "عرض وحذف سيرفرات MCP المسجلة", UiTheme.BTN);
        listMcpBtn.setOnClickListener(v -> SettingsDialogs.showManageMcpDialog(activity, this::setLiveStatus));
        col.addView(listMcpBtn);

        Button copySshBtn = UiTheme.makeFullWidthButton(activity, "نسخ مفتاح SSH العام (ed25519) للـ VPS و GitHub", UiTheme.SUCCESS);
        copySshBtn.setOnClickListener(v -> copyOrGenerateSshKey());
        col.addView(copySshBtn);

        Button addVpsBtn = UiTheme.makeFullWidthButton(activity, "إضافة اختصار سيرفر VPS إلى ~/.ssh/config", UiTheme.BTN);
        addVpsBtn.setOnClickListener(v -> SettingsDialogs.showAddVpsDialog(
                activity, this::setLiveStatus, txt -> remoteOutputText.setText(txt)));
        col.addView(addVpsBtn);

        Button viewVpsBtn = UiTheme.makeFullWidthButton(activity, "عرض اختصارات VPS المحفوظة", UiTheme.BTN);
        viewVpsBtn.setOnClickListener(v -> {
            remoteOutputText.setText(LinuxEnv.readSshConfig(activity));
            setLiveStatus("تم عرض اختصارات SSH/VPS.");
        });
        col.addView(viewVpsBtn);

        remoteOutputText = UiTheme.makeOutputBox(activity, "مفتاح SSH واختصارات VPS ستظهر هنا.");
        col.addView(remoteOutputText);
        scroll.addView(col);
        return scroll;
    }

    private View buildPermsScreen() {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        col.addView(makeSubHeader("الصلاحيات والطاقة"));

        wakeLockBtn = UiTheme.makeFullWidthButton(activity, "WakeLock: جاري الفحص...", UiTheme.PRIMARY);
        wakeLockBtn.setOnClickListener(v -> {
            Intent i = new Intent(activity, HubService.class);
            i.setAction(HubService.ACTION_TOGGLE_WAKELOCK);
            if (Build.VERSION.SDK_INT >= 26) activity.startForegroundService(i);
            else activity.startService(i);
            boolean next = !HubService.isWakeLockPreferred(activity);
            setLiveStatus(next ? "تم تفعيل WakeLock للاستمرارية 24/7." : "تم إيقاف WakeLock مؤقتاً.");
            wakeLockBtn.postDelayed(this::refreshState, 300);
        });
        col.addView(wakeLockBtn);

        batteryPermBtn = UiTheme.makeFullWidthButton(activity, "استثناء التطبيق من تحسين البطارية", UiTheme.BTN);
        batteryPermBtn.setOnClickListener(v -> openBatteryOptimizationSettings());
        col.addView(batteryPermBtn);

        micPermBtn = UiTheme.makeFullWidthButton(activity, "صلاحية الميكروفون (للمحادثة والتسجيل)", UiTheme.BTN);
        micPermBtn.setOnClickListener(v -> host.onRequestMicPermission());
        col.addView(micPermBtn);

        locPermBtn = UiTheme.makeFullWidthButton(activity, "صلاحية الموقع الجغرافي (GPS ومسح الواي فاي)", UiTheme.BTN);
        locPermBtn.setOnClickListener(v -> host.onRequestLocationPermission());
        col.addView(locPermBtn);

        camPermBtn = UiTheme.makeFullWidthButton(activity, "صلاحية الكاميرا (التقاط الصور)", UiTheme.BTN);
        camPermBtn.setOnClickListener(v -> host.onRequestCameraPermission());
        col.addView(camPermBtn);

        writeSettingsPermBtn = UiTheme.makeFullWidthButton(activity, "صلاحية تعديل سطوع الشاشة (WRITE_SETTINGS)", UiTheme.BTN);
        writeSettingsPermBtn.setOnClickListener(v -> openWriteSettingsPermission());
        col.addView(writeSettingsPermBtn);

        storagePermBtn = UiTheme.makeFullWidthButton(activity, "صلاحية الوصول لملفات الموبايل وكارت الميموري", UiTheme.BTN);
        storagePermBtn.setOnClickListener(v -> host.onRequestAllFilesPermission());
        col.addView(storagePermBtn);

        Button testSdBtn = UiTheme.makeFullWidthButton(activity, "اختبار القراءة والكتابة على /sdcard و /ext_sd", UiTheme.SUCCESS);
        testSdBtn.setOnClickListener(v -> {
            setLiveStatus("جاري اختبار القراءة والكتابة على الذاكرة وكارت الميموري...");
            new Thread(() -> {
                String result = LinuxEnv.testSdcardAccess(activity);
                setLiveStatus("اكتمل اختبار التخزين.");
                activity.runOnUiThread(() -> permsOutputText.setText(result));
            }, "agy-test-sd").start();
        });
        col.addView(testSdBtn);

        Button notifPermBtn = UiTheme.makeFullWidthButton(activity, "إعدادات إشعارات التطبيق", UiTheme.BTN);
        notifPermBtn.setOnClickListener(v -> openAppNotificationSettings());
        col.addView(notifPermBtn);

        permsOutputText = UiTheme.makeOutputBox(activity, "نتيجة اختبار التخزين والصلاحيات ستظهر هنا.");
        col.addView(permsOutputText);
        scroll.addView(col);
        return scroll;
    }

    private View buildServerScreen() {
        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);
        col.addView(makeSubHeader("التحكم في الخادم والسجلات"));

        Button restartBtn = UiTheme.makeFullWidthButton(activity, "إعادة تشغيل خادم أنتي جرافيتي", UiTheme.PRIMARY);
        restartBtn.setOnClickListener(v -> {
            setLiveStatus("تم طلب إعادة تشغيل الخادم.");
            host.onRestartHub(true);
        });
        col.addView(restartBtn);

        Button relaunchBtn = UiTheme.makeFullWidthButton(activity, "إعادة تشغيل التطبيق بالكامل (لتحديث الصلاحيات)", UiTheme.BTN);
        relaunchBtn.setOnClickListener(v -> host.onRelaunchApp());
        col.addView(relaunchBtn);

        Button stopBtn = UiTheme.makeFullWidthButton(activity, "إيقاف الخادم وإغلاق التطبيق بالكامل", UiTheme.DANGER);
        stopBtn.setOnClickListener(v -> host.onStopAndExitApp());
        col.addView(stopBtn);

        Button logBtn = UiTheme.makeFullWidthButton(activity, "تحديث ونسخ سجل الخادم (hub.log)", UiTheme.SUCCESS);
        logBtn.setOnClickListener(v -> {
            String logText = readHubLogTail(50);
            serverLogText.setText(logText);
            UiTheme.copyToClipboard(activity, "سجل خادم أنتي جرافيتي", logText);
            setLiveStatus("تم تحديث ونسخ سجل الخادم.");
        });
        col.addView(logBtn);

        col.addView(UiTheme.makeSectionHeading(activity, "تحديثات Nexus Shell التلقائية (OTA)"));

        Button checkUpdateBtn = UiTheme.makeFullWidthButton(activity,
                "التحقق من تحديث التطبيق الآن (v" + AppVersionInfo.getAppVersion(activity)
                        + " | CLI v" + AppVersionInfo.getAntigravityCliVersion(activity) + ")",
                UiTheme.PRIMARY);
        checkUpdateBtn.setOnClickListener(v -> AppUpdateManager.checkForUpdates(activity, true, msg -> {
            setLiveStatus(msg);
            activity.runOnUiThread(() -> serverLogText.setText(msg));
        }));
        col.addView(checkUpdateBtn);

        autoUpdateToggleBtn = UiTheme.makeFullWidthButton(activity, "الفحص التلقائي عند الفتح", UiTheme.BTN);
        autoUpdateToggleBtn.setOnClickListener(v -> {
            boolean next = !AppUpdateManager.isAutoCheckEnabled(activity);
            AppUpdateManager.setAutoCheckEnabled(activity, next);
            setLiveStatus("الفحص التلقائي للتحديثات: " + (next ? "مفعّل" : "معطّل"));
            refreshState();
        });
        col.addView(autoUpdateToggleBtn);

        updateTokenBtn = UiTheme.makeFullWidthButton(activity, "توكن GitHub للتحديث (للمستودع الخاص)", UiTheme.BTN);
        updateTokenBtn.setOnClickListener(v -> AppUpdateManager.showTokenConfigDialog(activity, msg -> {
            setLiveStatus(msg);
            refreshState();
        }));
        col.addView(updateTokenBtn);

        serverLogText = UiTheme.makeOutputBox(activity, "اضغط تحديث السجل لعرض آخر مخرجات الخادم.");
        col.addView(serverLogText);
        scroll.addView(col);
        return scroll;
    }

    public void refreshState() {
        activity.runOnUiThread(() -> {
            boolean debianReady = LinuxEnv.isInstalled(activity);
            String serverMode = HubService.isRunning()
                    ? (HubService.runningInDebian ? "Debian لينكس" : "الوضع الأساسي")
                    : "قيد التشغيل";
            String bridgeInfo = (HubService.activeBridge != null && HubService.activeBridge.getPort() > 0)
                    ? "شغال (23 أداة MCP، منفذ " + HubService.activeBridge.getPort() + ")" : "غير متصل";

            String verLine = AppVersionInfo.formatSummaryLine(activity);
            if (debianReady) {
                envSummaryText.setText(verLine + "\nالبيئة: " + serverMode + " | الجسر: " + bridgeInfo);
                new Thread(() -> {
                    long mb = LinuxEnv.getDiskUsageMb(LinuxEnv.getRootfsDir(activity));
                    activity.runOnUiThread(() -> envSummaryText.setText(
                            verLine + "\nالبيئة: " + serverMode + " (" + mb + " ميجا) | الجسر: " + bridgeInfo));
                }).start();
            } else {
                envSummaryText.setText(verLine + "\nالبيئة: Debian غير مثبتة | الخادم: " + serverMode);
            }

            boolean wlOn = HubService.isWakeLockPreferred(activity);
            wakeLockBtn.setText("WakeLock (تشغيل 24/7 في الخلفية): "
                    + (wlOn ? "مفعّل (اضغط للإيقاف المؤقت)" : "متوقف (اضغط للتشغيل)"));

            bridgeBatteryBtn.setText(capLabel("البطارية", AndroidBridgeServer.PREF_BATTERY));
            bridgeNetworkBtn.setText(capLabel("الشبكة", AndroidBridgeServer.PREF_NETWORK));
            bridgeClipboardBtn.setText(capLabel("الحافظة", AndroidBridgeServer.PREF_CLIPBOARD));
            bridgeNotifyBtn.setText(capLabel("الإشعارات المحلية", AndroidBridgeServer.PREF_NOTIFY));
            bridgeIntentsBtn.setText(capLabel("فتح الروابط والملفات", AndroidBridgeServer.PREF_INTENTS));
            bridgeHardwareBtn.setText(capLabel("الهاردوير والصوت والموقع والكاميرا", AndroidBridgeServer.PREF_HARDWARE));
            bridgeWifiBtn.setText(capLabel("الواي فاي (معلومات ومسح)", AndroidBridgeServer.PREF_WIFI));
            bridgeDialogBtn.setText(capLabel("مربعات الحوار التفاعلية", AndroidBridgeServer.PREF_DIALOG));
            bridgeAppsBtn.setText(capLabel("التطبيقات وتشغيلها", AndroidBridgeServer.PREF_APPS));

            boolean micOk = activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
            micPermBtn.setText("صلاحية الميكروفون: " + (micOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean locOk = activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED
                    || activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
            locPermBtn.setText("صلاحية الموقع الجغرافي (GPS): " + (locOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean camOk = activity.checkSelfPermission(Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED;
            camPermBtn.setText("صلاحية الكاميرا (CAMERA): " + (camOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean wsOk = Settings.System.canWrite(activity);
            writeSettingsPermBtn.setText("صلاحية تعديل سطوع الشاشة: " + (wsOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            storagePermBtn.setText("صلاحية الملفات (/sdcard و /ext_sd): "
                    + (host.hasAllFilesPermission() ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            PowerManager pm = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
            boolean batteryOk = pm != null && pm.isIgnoringBatteryOptimizations(activity.getPackageName());
            batteryPermBtn.setText("استثناء تحسين البطارية: "
                    + (batteryOk ? "مفعّل" : "غير مفعّل (اضغط للتفعيل)"));

            autoUpdateToggleBtn.setText("الفحص التلقائي للتحديثات عند الفتح: "
                    + (AppUpdateManager.isAutoCheckEnabled(activity) ? "مفعّل" : "معطّل"));
            updateTokenBtn.setText("توكن GitHub للتحديث: "
                    + (AppUpdateManager.hasGitHubToken(activity) ? "محفوظ (اضغط للتعديل)" : "غير محفوظ (للمستودع الخاص)"));
        });
    }

    private String capLabel(String name, String prefKey) {
        return name + ": " + (AndroidBridgeServer.isCapabilityEnabled(activity, prefKey) ? "مفعّل" : "معطّل");
    }

    private void toggleBridgeCap(String prefKey, String arabicLabel) {
        boolean next = !AndroidBridgeServer.isCapabilityEnabled(activity, prefKey);
        AndroidBridgeServer.setCapabilityEnabled(activity, prefKey, next);
        setLiveStatus(arabicLabel + ": " + (next ? "مفعّل الآن" : "معطّل الآن"));
        refreshState();
    }

    private void runSelfDiagnostics() {
        setLiveStatus("جاري تشغيل التشخيص الذاتي الكامل عبر HTTP MCP...");
        new Thread(() -> {
            String report = BridgeDiagnostics.runFullReport();
            setLiveStatus("اكتمل التشخيص الذاتي لجسر أندرويد.");
            activity.runOnUiThread(() -> bridgeOutputText.setText(report));
        }, "agy-self-diag").start();
    }

    private void copyOrGenerateSshKey() {
        String pub = LinuxEnv.readPublicSshKey(activity);
        if (pub != null && !pub.isEmpty()) {
            UiTheme.copyToClipboard(activity, "مفتاح SSH العام", pub);
            remoteOutputText.setText("المفتاح العام (id_ed25519.pub):\n" + pub);
            setLiveStatus("تم نسخ مفتاح SSH العام إلى الحافظة.");
            return;
        }
        setLiveStatus("جاري توليد مفتاح SSH جديد (ed25519)...");
        new Thread(() -> {
            String msg = LinuxEnv.generateSshKeyIfMissing(activity);
            String generated = LinuxEnv.readPublicSshKey(activity);
            activity.runOnUiThread(() -> {
                if (generated != null && !generated.isEmpty()) {
                    UiTheme.copyToClipboard(activity, "مفتاح SSH العام", generated);
                    remoteOutputText.setText("المفتاح العام (id_ed25519.pub):\n" + generated);
                    setLiveStatus("تم توليد ونسخ مفتاح SSH العام إلى الحافظة.");
                } else {
                    remoteOutputText.setText(msg);
                    setLiveStatus(msg);
                }
            });
        }, "agy-ssh-gen").start();
    }

    private void startManualDebianReinstallTask() {
        if (envTaskBusy) {
            setLiveStatus("هناك عملية قيد التنفيذ بالفعل، يرجى الانتظار.");
            return;
        }
        envTaskBusy = true;
        setLiveStatus("بدأ التجهيز السريع لبيئة Debian...");
        new Thread(() -> {
            try {
                LinuxEnv.installDebian(activity, new LinuxEnv.ProgressListener() {
                    @Override
                    public void onProgress(int percent, String headline, boolean announce) {
                        if (announce) setLiveStatus(headline + " (" + percent + "%)");
                        host.onAppendTerminalLine("[تجهيز " + percent + "%] " + headline);
                    }

                    @Override
                    public void onDetailLog(String rawLine) {
                        host.onAppendTerminalLine(rawLine);
                    }
                });
                setLiveStatus("تم التجهيز بنجاح! جاري إعادة تشغيل الخادم داخل لينكس...");
                host.onRestartHub(false);
            } catch (Exception e) {
                setLiveStatus("فشل التجهيز: " + e.getMessage());
                host.onAppendTerminalLine("[خطأ Debian] " + e.getMessage());
            } finally {
                envTaskBusy = false;
                refreshState();
            }
        }, "agy-debian-reinstall").start();
    }

    private void startDeleteDebianTask() {
        if (envTaskBusy) {
            setLiveStatus("يرجى انتظار انتهاء العملية الحالية أولاً.");
            return;
        }
        envTaskBusy = true;
        setLiveStatus("جاري حذف بيئة Debian مع الحفاظ على حسابك ومفاتيح SSH...");
        new Thread(() -> {
            try {
                host.onStopActiveTerminalCommand();
                activity.stopService(new Intent(activity, HubService.class));
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ignored) {
                }
                LinuxEnv.deleteDebian(activity);
                setLiveStatus("تم حذف بيئة Debian بنجاح، جاري إعادة تشغيل الخادم بالوضع الأساسي...");
                host.onRestartHub(false);
            } finally {
                envTaskBusy = false;
                refreshState();
            }
        }, "agy-debian-delete").start();
    }

    private void runQuickLinuxTool(String label, String bashCmd, TextView targetBox) {
        if (!LinuxEnv.isInstalled(activity)) {
            setLiveStatus("بيئة Debian غير مثبتة بعد.");
            return;
        }
        if (envTaskBusy) {
            setLiveStatus("هناك عملية أخرى قيد التنفيذ، انتظر حتى تنتهي.");
            return;
        }
        envTaskBusy = true;
        setLiveStatus("جاري تنفيذ: " + label + "...");
        host.onAppendTerminalLine("$ " + bashCmd);

        new Thread(() -> {
            StringBuilder outBuf = new StringBuilder();
            try {
                int code = LinuxEnv.runCommandBlocking(activity, bashCmd, line -> {
                    host.onAppendTerminalLine(line);
                    if (outBuf.length() < 8000) outBuf.append(line).append('\n');
                });
                final String finalOut = outBuf.toString().trim();
                activity.runOnUiThread(() -> {
                    if (targetBox != null && !finalOut.isEmpty()) targetBox.setText(finalOut);
                });
                setLiveStatus(code == 0
                        ? "تمت العملية بنجاح: " + label
                        : "انتهت العملية (" + label + ") بكود خطأ: " + code);
            } catch (Exception e) {
                setLiveStatus("خطأ أثناء تنفيذ " + label + ": " + e.getMessage());
                host.onAppendTerminalLine("[خطأ] " + e.getMessage());
            } finally {
                envTaskBusy = false;
                refreshState();
            }
        }, "agy-tool-install").start();
    }

    private void openWriteSettingsPermission() {
        if (Settings.System.canWrite(activity)) {
            setLiveStatus("صلاحية تعديل سطوع الشاشة ممنوحة بالفعل.");
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
            i.setData(Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(i);
        } catch (ActivityNotFoundException e) {
            setLiveStatus("تعذر فتح إعدادات تعديل النظام.");
        }
    }

    private void openBatteryOptimizationSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (ActivityNotFoundException ignored) {
                setLiveStatus("تعذر فتح إعدادات البطارية.");
            }
        }
    }

    private void openAppNotificationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName());
            activity.startActivity(i);
        } catch (ActivityNotFoundException e) {
            setLiveStatus("تعذر فتح إعدادات الإشعارات.");
        }
    }

    private String readHubLogTail(int maxLines) {
        File logFile = new File(activity.getFilesDir(), "hub.log");
        if (!logFile.exists()) return "لا يوجد سجل تشغيل بعد.";
        Deque<String> lines = new ArrayDeque<>(maxLines + 2);
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(logFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (lines.size() >= maxLines) lines.removeFirst();
                lines.addLast(line);
            }
        } catch (IOException e) {
            return "تعذر قراءة السجل: " + e.getMessage();
        }
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        return sb.length() == 0 ? "السجل فارغ." : sb.toString();
    }
}
