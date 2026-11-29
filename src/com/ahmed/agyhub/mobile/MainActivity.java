package com.ahmed.agyhub.mobile;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_STARTUP_PERMS = 1001;
    private static final int REQ_MIC_FOR_WEB = 1002;
    private static final int REQ_STORAGE_LEGACY = 1003;
    private static final int MAX_TERM_LINES = 1500;

    private static final String MAIN_JS_OLD = "if(!c&&d.current.size===0)return f.current=a;";
    private static final String MAIN_JS_NEW = "return a;";

    private static final int COLOR_BG = Color.parseColor("#0F172A");
    private static final int COLOR_SURFACE = Color.parseColor("#1E293B");
    private static final int COLOR_BTN = Color.parseColor("#334155");
    private static final int COLOR_PRIMARY = Color.parseColor("#2563EB");
    private static final int COLOR_DANGER = Color.parseColor("#991B1B");
    private static final int COLOR_SUCCESS = Color.parseColor("#166534");
    private static final int COLOR_TEXT = Color.parseColor("#F8FAFC");
    private static final int COLOR_MUTED = Color.parseColor("#CBD5E1");

    // Top Tabs
    private Button tabHubBtn;
    private Button tabTermBtn;
    private Button tabSettingsBtn;
    private View hubPane;
    private View termPane;
    private View settingsPane;

    // Tab 1: Hub
    private TextView hubStatusText;
    private WebView webView;
    private String a11yScript;
    private String loadedUrl = null;
    private PermissionRequest pendingWebPermissionRequest = null;

    // Tab 2: Accessible Line-by-Line Terminal
    private TextView termStatusText;
    private ListView termListView;
    private final ArrayList<String> termLines = new ArrayList<>();
    private ArrayAdapter<String> termAdapter;
    private EditText termInput;
    private volatile Process activeTermProcess = null;

    // Tab 3: Settings & Linux Manager
    private TextView envSummaryText;
    private TextView envLiveStatusText;
    private Button installDebianBtn;
    private Button micPermBtn;
    private Button storagePermBtn;
    private Button batteryPermBtn;
    private TextView logViewerText;
    private volatile boolean envTaskBusy = false;
    private boolean hadAllFilesPermission = false;

    private volatile String cachedMainJsUrl = null;
    private volatile byte[] cachedMainJsBytes = null;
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
                if (url == null && port > 0) {
                    url = "http://127.0.0.1:" + port + "/";
                }
                if (url != null) {
                    loadHubIfNeeded(url, linuxMode);
                }
                refreshSettingsState();
            } else if (HubService.ACTION_HUB_ERROR.equals(action)) {
                String msg = intent.getStringExtra(HubService.EXTRA_MESSAGE);
                updateHubStatus("خطأ: " + (msg != null ? msg : "تعذر تشغيل الخادم"));
                refreshSettingsState();
            } else if (HubService.ACTION_AUTH_URL.equals(action)) {
                String url = intent.getStringExtra(HubService.EXTRA_URL);
                if (url != null && !url.equals(lastOpenedAuthUrl)) {
                    lastOpenedAuthUrl = url;
                    openInCustomTab(url);
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        hadAllFilesPermission = hasAllFilesPermission();
        a11yScript = readAssetText("a11y_fix.js");
        buildUi();
        requestStartupPermissions();
        registerHubReceiver();
        startHubService(false);

        if (HubService.isRunning() && HubService.activeUrl != null) {
            loadHubIfNeeded(HubService.activeUrl, HubService.runningInDebian);
        }
        refreshSettingsState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean nowHasAllFiles = hasAllFilesPermission();
        if (!hadAllFilesPermission && nowHasAllFiles) {
            hadAllFilesPermission = true;
            setEnvLiveStatus("تم تفعيل إذن الملفات! جاري إعادة تشغيل التطبيق لتحديث صلاحية /sdcard...");
            Toast.makeText(this, "تم تفعيل إذن الملفات، جاري إعادة التشغيل لتفعيل /sdcard", Toast.LENGTH_SHORT).show();
            relaunchAppCleanly();
            return;
        }
        hadAllFilesPermission = nowHasAllFiles;
        refreshSettingsState();
    }

    private void relaunchAppCleanly() {
        stopActiveTerminalCommand();
        stopService(new Intent(this, HubService.class));
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(launch);
        }
        finish();
        Runtime.getRuntime().exit(0);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setBackgroundColor(COLOR_SURFACE);
        tabBar.setPadding(dp(4), dp(4), dp(4), dp(4));

        tabHubBtn = makeTabButton("أنتي جرافيتي", "تبويب واجهة أنتي جرافيتي الرئيسية");
        tabTermBtn = makeTabButton("التيرمينال", "تبويب تيرمينال لينكس");
        tabSettingsBtn = makeTabButton("الإعدادات", "تبويب إعدادات بيئة لينكس والأدوات والصلاحيات");

        tabHubBtn.setOnClickListener(v -> selectTab(0));
        tabTermBtn.setOnClickListener(v -> selectTab(1));
        tabSettingsBtn.setOnClickListener(v -> selectTab(2));

        tabBar.addView(tabHubBtn);
        tabBar.addView(tabTermBtn);
        tabBar.addView(tabSettingsBtn);
        root.addView(tabBar);

        FrameLayout content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        hubPane = buildHubPane();
        termPane = buildTerminalPane();
        settingsPane = buildSettingsPane();

        content.addView(hubPane);
        content.addView(termPane);
        content.addView(settingsPane);
        root.addView(content);

        setContentView(root);
        selectTab(0);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private View buildHubPane() {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout statusBar = new LinearLayout(this);
        statusBar.setOrientation(LinearLayout.HORIZONTAL);
        statusBar.setGravity(Gravity.CENTER_VERTICAL);
        statusBar.setBackgroundColor(Color.parseColor("#162033"));
        statusBar.setPadding(dp(8), dp(4), dp(8), dp(4));

        hubStatusText = new TextView(this);
        hubStatusText.setText("جاري تشغيل خادم أنتي جرافيتي...");
        hubStatusText.setTextColor(COLOR_TEXT);
        hubStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hubStatusText.setMaxLines(2);
        hubStatusText.setEllipsize(TextUtils.TruncateAt.END);
        hubStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        hubStatusText.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));
        statusBar.addView(hubStatusText);

        Button reloadBtn = makeCompactButton("تحديث", "تحديث صفحة أنتي جرافيتي", COLOR_BTN);
        reloadBtn.setOnClickListener(v -> {
            if (loadedUrl != null) {
                webView.reload();
                updateHubStatus("جاري تحديث الصفحة...");
            } else if (HubService.isRunning() && HubService.activeUrl != null) {
                loadHubIfNeeded(HubService.activeUrl, HubService.runningInDebian);
            } else {
                startHubService(true);
                updateHubStatus("جاري إعادة تشغيل الخادم...");
            }
        });
        statusBar.addView(reloadBtn);
        pane.addView(statusBar);

        webView = new WebView(this);
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        webView.setBackgroundColor(COLOR_BG);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new HubWebViewClient());
        webView.setWebChromeClient(new HubWebChromeClient());

        pane.addView(webView);
        return pane;
    }

    private View buildTerminalPane() {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setPadding(dp(8), dp(8), dp(8), dp(8));
        pane.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        termStatusText = new TextView(this);
        termStatusText.setText("تيرمينال لينكس جاهز. اسحب على القائمة لقراءة المخرجات سطراً بسطر، واضغط مرتين على أي سطر لنسخه.");
        termStatusText.setTextColor(COLOR_MUTED);
        termStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        termStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        termStatusText.setPadding(dp(4), dp(4), dp(4), dp(8));
        pane.addView(termStatusText);

        termLines.add("مرحباً بك في تيرمينال Debian لينكس.");
        termLines.add("كل سطر هنا عنصر مستقل لقارئ الشاشة، والضغط عليه ينسخه مباشرة.");

        termListView = new ListView(this);
        termListView.setBackgroundColor(Color.parseColor("#020617"));
        termListView.setDivider(new ColorDrawable(Color.parseColor("#1E293B")));
        termListView.setDividerHeight(dp(1));
        termListView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        termAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, termLines) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv;
                if (convertView instanceof TextView) {
                    tv = (TextView) convertView;
                } else {
                    tv = new TextView(MainActivity.this);
                    tv.setTypeface(Typeface.MONOSPACE);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    tv.setPadding(dp(10), dp(8), dp(10), dp(8));
                    tv.setMinHeight(dp(40));
                    tv.setGravity(Gravity.CENTER_VERTICAL);
                    tv.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
                }
                String line = getItem(position);
                if (line == null) line = "";
                // NEVER set contentDescription on TextView items so TalkBack/Jieshuo reads actual text
                tv.setText(line);
                if (line.startsWith("root@debian:") || line.startsWith("$ ")) {
                    tv.setTextColor(Color.parseColor("#38BDF8"));
                } else if (line.startsWith("[خطأ")) {
                    tv.setTextColor(Color.parseColor("#FCA5A5"));
                } else {
                    tv.setTextColor(Color.parseColor("#E2E8F0"));
                }
                return tv;
            }
        };
        termListView.setAdapter(termAdapter);
        termListView.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < termLines.size()) {
                String line = termLines.get(position);
                copyToClipboard("سطر من التيرمينال", line);
                String preview = line.length() > 70 ? line.substring(0, 70) + "..." : line;
                termStatusText.setText("تم نسخ السطر: " + preview);
            }
        });
        pane.addView(termListView);

        termInput = new EditText(this);
        termInput.setHint("اكتب أمر لينكس هنا (مثل: ls /sdcard أو python3 --version)");
        termInput.setHintTextColor(Color.parseColor("#94A3B8"));
        termInput.setTextColor(COLOR_TEXT);
        termInput.setBackgroundColor(COLOR_SURFACE);
        termInput.setPadding(dp(12), dp(12), dp(12), dp(12));
        termInput.setMinHeight(dp(48));
        termInput.setSingleLine(true);
        termInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        inLp.topMargin = dp(8);
        termInput.setLayoutParams(inLp);
        termInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN)) {
                runTerminalInputCommand();
                return true;
            }
            return false;
        });
        pane.addView(termInput);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        actLp.topMargin = dp(8);
        actions.setLayoutParams(actLp);

        Button runBtn = makeEqualActionButton("تنفيذ", "تنفيذ الأمر المكتوب", COLOR_PRIMARY);
        runBtn.setOnClickListener(v -> runTerminalInputCommand());

        Button stopCmdBtn = makeEqualActionButton("إيقاف", "إيقاف الأمر الجاري", COLOR_DANGER);
        stopCmdBtn.setOnClickListener(v -> stopActiveTerminalCommand());

        Button lastOutBtn = makeEqualActionButton("آخر مخرج", "قراءة آخر سطر مخرج", COLOR_SUCCESS);
        lastOutBtn.setOnClickListener(v -> announceLastTerminalOutput());

        Button copyAllBtn = makeEqualActionButton("نسخ الكل", "نسخ كل مخرجات التيرمينال", COLOR_BTN);
        copyAllBtn.setOnClickListener(v -> {
            StringBuilder all = new StringBuilder();
            for (String l : termLines) {
                all.append(l).append('\n');
            }
            copyToClipboard("كل مخرجات التيرمينال", all.toString());
            termStatusText.setText("تم نسخ جميع الأسطر (" + termLines.size() + " سطر).");
        });

        Button clearBtn = makeEqualActionButton("مسح", "مسح شاشة التيرمينال", COLOR_BTN);
        clearBtn.setOnClickListener(v -> {
            termLines.clear();
            termAdapter.notifyDataSetChanged();
            termStatusText.setText("تم مسح شاشة التيرمينال.");
        });

        actions.addView(runBtn);
        actions.addView(stopCmdBtn);
        actions.addView(lastOutBtn);
        actions.addView(copyAllBtn);
        actions.addView(clearBtn);
        pane.addView(actions);

        return pane;
    }

    private void announceLastTerminalOutput() {
        for (int i = termLines.size() - 1; i >= 0; i--) {
            String l = termLines.get(i).trim();
            if (!l.isEmpty()) {
                termStatusText.setText("آخر مخرج: " + l);
                termListView.setSelection(i);
                return;
            }
        }
        termStatusText.setText("لا توجد مخرجات بعد.");
    }

    private View buildSettingsPane() {
        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(12), dp(12), dp(12), dp(24));

        // Section 1: Linux Environment
        container.addView(makeSectionHeading("1. بيئة لينكس الكاملة (Debian ARM64)"));

        envSummaryText = new TextView(this);
        envSummaryText.setTextColor(COLOR_TEXT);
        envSummaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        envSummaryText.setPadding(dp(4), dp(4), dp(4), dp(6));
        container.addView(envSummaryText);

        envLiveStatusText = new TextView(this);
        envLiveStatusText.setText("الحالة: جاهز.");
        envLiveStatusText.setTextColor(Color.parseColor("#38BDF8"));
        envLiveStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        envLiveStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        envLiveStatusText.setPadding(dp(4), dp(4), dp(4), dp(10));
        container.addView(envLiveStatusText);

        installDebianBtn = makeFullWidthButton(
                "تثبيت بيئة Debian الأساسية (bash + git + python3 + pip + apt)",
                COLOR_PRIMARY
        );
        installDebianBtn.setOnClickListener(v -> startDebianInstallTask());
        container.addView(installDebianBtn);

        Button cleanCacheBtn = makeFullWidthButton("تنظيف كاش apt و pip لتوفير المساحة", COLOR_BTN);
        cleanCacheBtn.setOnClickListener(v -> runQuickLinuxTool(
                "تنظيف الكاش",
                "apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip && echo 'تم تنظيف الكاش بنجاح.'"
        ));
        container.addView(cleanCacheBtn);

        Button deleteDebianBtn = makeFullWidthButton(
                "حذف بيئة Debian (مع الحفاظ على حسابك ومحادثاتك)",
                COLOR_DANGER
        );
        deleteDebianBtn.setOnClickListener(v -> startDeleteDebianTask());
        container.addView(deleteDebianBtn);

        // Section 2: One-Tap Tool Installer
        container.addView(makeSectionHeading("2. تثبيت الأدوات الإضافية بضغطة واحدة"));

        Button nodeBtn = makeFullWidthButton("تثبيت Node.js و npm", COLOR_SUCCESS);
        nodeBtn.setOnClickListener(v -> runQuickLinuxTool(
                "Node.js و npm",
                "apt-get update && apt-get install -y --no-install-recommends nodejs npm && apt-get clean && rm -rf /var/lib/apt/lists/* && node -v && npm -v"
        ));
        container.addView(nodeBtn);

        Button ffmpegBtn = makeFullWidthButton("تثبيت FFmpeg (للصوت والفيديو)", COLOR_SUCCESS);
        ffmpegBtn.setOnClickListener(v -> runQuickLinuxTool(
                "FFmpeg",
                "apt-get update && apt-get install -y --no-install-recommends ffmpeg && apt-get clean && rm -rf /var/lib/apt/lists/* && ffmpeg -version | head -n 1"
        ));
        container.addView(ffmpegBtn);

        Button sqliteBtn = makeFullWidthButton("تثبيت SQLite3 و jq و unzip", COLOR_SUCCESS);
        sqliteBtn.setOnClickListener(v -> runQuickLinuxTool(
                "SQLite3 و jq و unzip",
                "apt-get update && apt-get install -y --no-install-recommends sqlite3 jq unzip && apt-get clean && rm -rf /var/lib/apt/lists/* && sqlite3 --version"
        ));
        container.addView(sqliteBtn);

        Button gccBtn = makeFullWidthButton("تثبيت أدوات البناء (GCC و Make)", COLOR_SUCCESS);
        gccBtn.setOnClickListener(v -> runQuickLinuxTool(
                "أدوات البناء GCC",
                "apt-get update && apt-get install -y --no-install-recommends build-essential && apt-get clean && rm -rf /var/lib/apt/lists/* && gcc --version | head -n 1"
        ));
        container.addView(gccBtn);

        Button ytdlpBtn = makeFullWidthButton("تثبيت أداة yt-dlp عبر pip", COLOR_SUCCESS);
        ytdlpBtn.setOnClickListener(v -> runQuickLinuxTool(
                "yt-dlp",
                "pip install --upgrade yt-dlp && yt-dlp --version"
        ));
        container.addView(ytdlpBtn);

        // Section 3: Permissions & Storage Verification
        container.addView(makeSectionHeading("3. الصلاحيات والنظام"));

        micPermBtn = makeFullWidthButton("صلاحية الميكروفون (للمحادثة المباشرة)", COLOR_BTN);
        micPermBtn.setOnClickListener(v -> requestMicrophonePermission());
        container.addView(micPermBtn);

        storagePermBtn = makeFullWidthButton("صلاحية الوصول لملفات الموبايل (/sdcard)", COLOR_BTN);
        storagePermBtn.setOnClickListener(v -> requestAllFilesPermission());
        container.addView(storagePermBtn);

        Button testSdBtn = makeFullWidthButton("اختبار قراءة ملفات /sdcard داخل لينكس", COLOR_PRIMARY);
        testSdBtn.setOnClickListener(v -> {
            setEnvLiveStatus("جاري اختبار قراءة /sdcard من أندرويد ومن داخل Debian...");
            new Thread(() -> {
                String result = LinuxEnv.testSdcardAccess(this);
                setEnvLiveStatus(result);
                runOnUiThread(() -> logViewerText.setText(result));
            }, "agy-test-sd").start();
        });
        container.addView(testSdBtn);

        batteryPermBtn = makeFullWidthButton("استثناء التطبيق من تحسين البطارية", COLOR_BTN);
        batteryPermBtn.setOnClickListener(v -> openBatteryOptimizationSettings());
        container.addView(batteryPermBtn);

        Button notifPermBtn = makeFullWidthButton("إعدادات إشعارات التطبيق", COLOR_BTN);
        notifPermBtn.setOnClickListener(v -> openAppNotificationSettings());
        container.addView(notifPermBtn);

        // Section 4: Server & Logs
        container.addView(makeSectionHeading("4. التحكم في الخادم والسجلات"));

        Button restartHubBtn = makeFullWidthButton("إعادة تشغيل خادم أنتي جرافيتي", COLOR_PRIMARY);
        restartHubBtn.setOnClickListener(v -> {
            loadedUrl = null;
            startHubService(true);
            updateHubStatus("جاري إعادة تشغيل الخادم...");
            setEnvLiveStatus("تم طلب إعادة تشغيل خادم أنتي جرافيتي.");
            selectTab(0);
        });
        container.addView(restartHubBtn);

        Button relaunchAppBtn = makeFullWidthButton("إعادة تشغيل التطبيق بالكامل (لتحديث الصلاحيات)", COLOR_BTN);
        relaunchAppBtn.setOnClickListener(v -> relaunchAppCleanly());
        container.addView(relaunchAppBtn);

        Button stopHubBtn = makeFullWidthButton("إيقاف الخادم وإغلاق التطبيق بالكامل", COLOR_DANGER);
        stopHubBtn.setOnClickListener(v -> {
            stopActiveTerminalCommand();
            stopService(new Intent(this, HubService.class));
            finish();
        });
        container.addView(stopHubBtn);

        Button showLogBtn = makeFullWidthButton("تحديث ونسخ سجل الخادم (hub.log)", COLOR_BTN);
        showLogBtn.setOnClickListener(v -> {
            String logText = readHubLogTail(50);
            logViewerText.setText(logText);
            copyToClipboard("سجل خادم أنتي جرافيتي", logText);
        });
        container.addView(showLogBtn);

        logViewerText = new TextView(this);
        logViewerText.setBackgroundColor(Color.parseColor("#020617"));
        logViewerText.setTextColor(Color.parseColor("#CBD5E1"));
        logViewerText.setTypeface(Typeface.MONOSPACE);
        logViewerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        logViewerText.setPadding(dp(10), dp(10), dp(10), dp(10));
        logViewerText.setTextIsSelectable(true);
        logViewerText.setText("اضغط على زر تحديث السجل لعرض آخر مخرجات الخادم.");
        LinearLayout.LayoutParams logLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        logLp.topMargin = dp(8);
        logViewerText.setLayoutParams(logLp);
        container.addView(logViewerText);

        scroll.addView(container);
        return scroll;
    }

    private void selectTab(int index) {
        hubPane.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        termPane.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        settingsPane.setVisibility(index == 2 ? View.VISIBLE : View.GONE);

        styleTabButton(tabHubBtn, index == 0);
        styleTabButton(tabTermBtn, index == 1);
        styleTabButton(tabSettingsBtn, index == 2);

        if (index == 2) {
            refreshSettingsState();
        }
    }

    private void styleTabButton(Button btn, boolean selected) {
        btn.setSelected(selected);
        btn.setBackgroundColor(selected ? COLOR_PRIMARY : COLOR_BTN);
        btn.setTextColor(COLOR_TEXT);
    }

    private void refreshSettingsState() {
        runOnUiThread(() -> {
            boolean debianReady = LinuxEnv.isInstalled(this);
            String serverMode = HubService.isRunning()
                    ? (HubService.runningInDebian ? "يعمل داخل Debian لينكس" : "يعمل بالوضع الأساسي")
                    : "قيد التشغيل أو متوقف";

            if (debianReady) {
                installDebianBtn.setText("إعادة تثبيت / إصلاح بيئة Debian الأساسية");
                envSummaryText.setText("حالة Debian: مثبتة وجاهزة.\nحالة الخادم: " + serverMode
                        + "\nمسار مساحة العمل: /root/workspace (وربط /sdcard و /storage/emulated/0 مفعل).");
                new Thread(() -> {
                    long mb = LinuxEnv.getDiskUsageMb(LinuxEnv.getRootfsDir(this));
                    runOnUiThread(() -> envSummaryText.setText(
                            "حالة Debian: مثبتة وجاهزة (" + mb + " ميجابايت).\n"
                                    + "حالة الخادم: " + serverMode + "\n"
                                    + "مسار مساحة العمل: /root/workspace (مع اختصار /root/workspace/sdcard)"
                    ));
                }).start();
            } else {
                installDebianBtn.setText("تثبيت بيئة Debian الأساسية (~34 ميجا تحميل / ~150 ميجا بعد الفك)");
                envSummaryText.setText("حالة Debian: غير مثبتة بعد.\nحالة الخادم: " + serverMode
                        + "\nثبّت البيئة لتشغيل apt و pip و git و python3 و node بحرية كاملة.");
            }

            boolean micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
            micPermBtn.setText("صلاحية الميكروفون: " + (micOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean storageOk = hasAllFilesPermission();
            storagePermBtn.setText("صلاحية ملفات الموبايل (/sdcard): "
                    + (storageOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean batteryOk = isBatteryOptimizationIgnored();
            batteryPermBtn.setText("استثناء تحسين البطارية: "
                    + (batteryOk ? "مفعّل" : "غير مفعّل (اضغط للتفعيل)"));
        });
    }

    private void startDebianInstallTask() {
        if (envTaskBusy) {
            setEnvLiveStatus("هناك عملية قيد التنفيذ بالفعل، يرجى الانتظار.");
            return;
        }
        envTaskBusy = true;
        setEnvLiveStatus("بدأ تثبيت بيئة Debian ARM64، يرجى إبقاء التطبيق مفتوحاً...");

        new Thread(() -> {
            try {
                LinuxEnv.installDebian(this, msg -> {
                    setEnvLiveStatus(msg);
                    appendTerminalLine("[إعداد Debian] " + msg);
                });
                setEnvLiveStatus("تم تثبيت بيئة Debian بنجاح! جاري إعادة تشغيل خادم أنتي جرافيتي داخل لينكس...");
                loadedUrl = null;
                startHubService(true);
            } catch (Exception e) {
                setEnvLiveStatus("فشل تثبيت Debian: " + e.getMessage());
                appendTerminalLine("[خطأ Debian] " + e.getMessage());
            } finally {
                envTaskBusy = false;
                refreshSettingsState();
            }
        }, "agy-debian-install").start();
    }

    private void startDeleteDebianTask() {
        if (envTaskBusy) {
            setEnvLiveStatus("يرجى انتظار انتهاء العملية الحالية أولاً.");
            return;
        }
        envTaskBusy = true;
        setEnvLiveStatus("جاري حذف بيئة Debian مع الحفاظ على تسجيل الدخول والمحادثات...");
        new Thread(() -> {
            try {
                stopActiveTerminalCommand();
                stopService(new Intent(this, HubService.class));
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ignored) {
                }
                LinuxEnv.deleteDebian(this);
                setEnvLiveStatus("تم حذف بيئة Debian بنجاح، جاري إعادة تشغيل الخادم بالوضع الأساسي...");
                loadedUrl = null;
                startHubService(true);
            } finally {
                envTaskBusy = false;
                refreshSettingsState();
            }
        }, "agy-debian-delete").start();
    }

    private void runQuickLinuxTool(String label, String bashCmd) {
        if (!LinuxEnv.isInstalled(this)) {
            setEnvLiveStatus("يرجى تثبيت بيئة Debian الأساسية أولاً من الزر الأعلى.");
            return;
        }
        if (envTaskBusy) {
            setEnvLiveStatus("هناك عملية تثبيت أخرى قيد التنفيذ، انتظر حتى تنتهي.");
            return;
        }
        envTaskBusy = true;
        setEnvLiveStatus("جاري تنفيذ: " + label + "...");
        appendTerminalLine("$ " + bashCmd);

        new Thread(() -> {
            try {
                int code = LinuxEnv.runCommandBlocking(this, bashCmd, this::appendTerminalLine);
                if (code == 0) {
                    setEnvLiveStatus("تمت العملية بنجاح: " + label);
                } else {
                    setEnvLiveStatus("انتهت العملية (" + label + ") بكود خطأ: " + code);
                }
            } catch (Exception e) {
                setEnvLiveStatus("خطأ أثناء تنفيذ " + label + ": " + e.getMessage());
                appendTerminalLine("[خطأ] " + e.getMessage());
            } finally {
                envTaskBusy = false;
                refreshSettingsState();
            }
        }, "agy-tool-install").start();
    }

    private void runTerminalInputCommand() {
        String cmd = termInput.getText().toString().trim();
        if (cmd.isEmpty()) return;

        if (!LinuxEnv.isInstalled(this)) {
            termStatusText.setText("بيئة Debian غير مثبتة بعد. افتح تبويب الإعدادات وثبّتها أولاً.");
            appendTerminalLine("تنبيه: يرجى تثبيت بيئة Debian من تبويب الإعدادات أولاً.");
            return;
        }

        if (activeTermProcess != null) {
            termStatusText.setText("هناك أمر قيد التشغيل، أوقفه أولاً أو انتظر انتهاءه.");
            return;
        }

        termInput.setText("");
        termStatusText.setText("جاري تنفيذ الأمر: " + cmd);
        appendTerminalLine("root@debian:~# " + cmd);

        new Thread(() -> {
            String lastNonEmpty = null;
            int count = 0;
            try {
                Process p = LinuxEnv.startInteractiveCommand(this, cmd);
                activeTermProcess = p;
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        appendTerminalLine(line);
                        count++;
                        if (!line.trim().isEmpty()) {
                            lastNonEmpty = line.trim();
                        }
                    }
                }
                int code = p.waitFor();
                final String summary = lastNonEmpty;
                final int lineCount = count;
                runOnUiThread(() -> {
                    if (code == 0) {
                        if (summary != null) {
                            termStatusText.setText("انتهى الأمر (" + lineCount + " سطر). آخر سطر: " + summary);
                        } else {
                            termStatusText.setText("انتهى الأمر بنجاح بدون مخرجات.");
                        }
                    } else {
                        termStatusText.setText("انتهى الأمر بكود خطأ " + code
                                + (summary != null ? ". آخر سطر: " + summary : ""));
                    }
                });
            } catch (Exception e) {
                appendTerminalLine("[خطأ] " + e.getMessage());
                runOnUiThread(() -> termStatusText.setText("فشل تشغيل الأمر: " + e.getMessage()));
            } finally {
                activeTermProcess = null;
            }
        }, "agy-term-cmd").start();
    }

    private void stopActiveTerminalCommand() {
        Process p = activeTermProcess;
        activeTermProcess = null;
        if (p != null) {
            p.destroy();
            p.destroyForcibly();
            appendTerminalLine("[تم إيقاف الأمر]");
            runOnUiThread(() -> termStatusText.setText("تم إيقاف الأمر الجاري."));
        }
    }

    private void appendTerminalLine(String line) {
        if (line == null) return;
        runOnUiThread(() -> {
            while (termLines.size() >= MAX_TERM_LINES) {
                termLines.remove(0);
            }
            termLines.add(line);
            if (termAdapter != null) {
                termAdapter.notifyDataSetChanged();
            }
            if (termListView != null && !termLines.isEmpty()) {
                termListView.setSelection(termLines.size() - 1);
            }
        });
    }

    private void setEnvLiveStatus(String text) {
        runOnUiThread(() -> {
            if (envLiveStatusText != null) {
                envLiveStatusText.setText(text);
            }
        });
    }

    private void updateHubStatus(String text) {
        runOnUiThread(() -> {
            if (hubStatusText != null) {
                hubStatusText.setText(text);
            }
        });
    }

    private void requestStartupPermissions() {
        List<String> needed = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) {
            requestPermissions(needed.toArray(new String[0]), REQ_STARTUP_PERMS);
        }
    }

    private void requestMicrophonePermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            setEnvLiveStatus("صلاحية الميكروفون ممنوحة بالفعل.");
            return;
        }
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_STARTUP_PERMS);
    }

    private boolean hasAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (ActivityNotFoundException e) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (ActivityNotFoundException ignored) {
                    setEnvLiveStatus("تعذر فتح إعدادات صلاحية الملفات.");
                }
            }
        } else {
            requestPermissions(
                    new String[]{
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                    },
                    REQ_STORAGE_LEGACY
            );
        }
    }

    private boolean isBatteryOptimizationIgnored() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void openBatteryOptimizationSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (ActivityNotFoundException ignored) {
                setEnvLiveStatus("تعذر فتح إعدادات البطارية.");
            }
        }
    }

    private void openAppNotificationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            setEnvLiveStatus("تعذر فتح إعدادات الإشعارات.");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC_FOR_WEB && pendingWebPermissionRequest != null) {
            PermissionRequest req = pendingWebPermissionRequest;
            pendingWebPermissionRequest = null;
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                req.grant(req.getResources());
            } else {
                req.deny();
            }
        }
        refreshSettingsState();
    }

    private void startHubService(boolean restart) {
        Intent serviceIntent = new Intent(this, HubService.class);
        if (restart) {
            serviceIntent.setAction(HubService.ACTION_RESTART);
        }
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }

    private void registerHubReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(HubService.ACTION_HUB_READY);
        filter.addAction(HubService.ACTION_HUB_ERROR);
        filter.addAction(HubService.ACTION_AUTH_URL);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(hubReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(hubReceiver, filter);
        }
    }

    private void loadHubIfNeeded(String hubUrl, boolean linuxMode) {
        if (hubUrl == null) return;
        if (hubUrl.equals(loadedUrl) && webView.getUrl() != null) {
            return;
        }
        loadedUrl = hubUrl;
        updateHubStatus(linuxMode
                ? "تم الاتصال بالخادم (بيئة Debian لينكس)، جاري التحميل..."
                : "تم الاتصال بالخادم (الوضع الأساسي)، جاري التحميل...");
        webView.loadUrl(hubUrl);
    }

    private boolean isLocalHost(String host) {
        return "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host);
    }

    private boolean isExternalUrl(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            return false;
        }
        String host = uri.getHost();
        if (host == null) return false;
        return !isLocalHost(host);
    }

    private void openInCustomTab(String url) {
        runOnUiThread(() -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            Bundle extras = new Bundle();
            extras.putBinder("android.support.customtabs.extra.SESSION", null);
            extras.putInt("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF0F172A);
            intent.putExtras(extras);
            intent.setPackage("com.android.chrome");
            try {
                startActivity(intent);
            } catch (ActivityNotFoundException e) {
                intent.setPackage(null);
                try {
                    startActivity(intent);
                } catch (ActivityNotFoundException ignored) {
                    updateHubStatus("لا يوجد متصفح متاح لفتح رابط تسجيل الدخول");
                    return;
                }
            }
            updateHubStatus("تم فتح تسجيل الدخول في كروم");
        });
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(this, "تم النسخ إلى الحافظة", Toast.LENGTH_SHORT).show();
        }
    }

    private String readHubLogTail(int maxLines) {
        File logFile = new File(getFilesDir(), "hub.log");
        if (!logFile.exists()) {
            return "لا يوجد سجل تشغيل بعد.";
        }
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
        for (String l : lines) {
            sb.append(l).append('\n');
        }
        return sb.length() == 0 ? "السجل فارغ." : sb.toString();
    }

    private String readAssetText(String name) {
        try (InputStream is = getAssets().open(name);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private Button makeTabButton(String label, String contentDesc) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setContentDescription(contentDesc);
        btn.setAllCaps(false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setMinHeight(dp(48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        lp.setMargins(dp(3), dp(2), dp(3), dp(2));
        btn.setLayoutParams(lp);
        return btn;
    }

    private Button makeCompactButton(String label, String contentDesc, int bgColor) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setContentDescription(contentDesc);
        btn.setTextColor(COLOR_TEXT);
        btn.setBackgroundColor(bgColor);
        btn.setAllCaps(false);
        btn.setMinWidth(dp(48));
        btn.setMinHeight(dp(48));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setPadding(dp(6), dp(4), dp(6), dp(4));
        return btn;
    }

    private Button makeEqualActionButton(String label, String contentDesc, int bgColor) {
        Button btn = makeCompactButton(label, contentDesc, bgColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        lp.setMargins(dp(2), 0, dp(2), 0);
        btn.setLayoutParams(lp);
        return btn;
    }

    private Button makeFullWidthButton(String label, int bgColor) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextColor(COLOR_TEXT);
        btn.setBackgroundColor(bgColor);
        btn.setAllCaps(false);
        btn.setMinHeight(dp(50));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        btn.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(8);
        btn.setLayoutParams(lp);
        return btn;
    }

    private TextView makeSectionHeading(String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(Color.parseColor("#38BDF8"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) {
            tv.setAccessibilityHeading(true);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(16);
        lp.bottomMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
        ));
    }

    private class HubWebViewClient extends WebViewClient {

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (request == null || !"GET".equalsIgnoreCase(request.getMethod())) {
                return null;
            }
            Uri uri = request.getUrl();
            if (uri == null || !isLocalHost(uri.getHost()) || !"/main.js".equals(uri.getPath())) {
                return null;
            }

            String urlStr = uri.toString();
            byte[] patched = cachedMainJsBytes;
            if (patched == null || !urlStr.equals(cachedMainJsUrl)) {
                patched = fetchAndPatchMainJs(urlStr);
                if (patched == null) {
                    return null;
                }
                cachedMainJsUrl = urlStr;
                cachedMainJsBytes = patched;
            }

            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-cache");
            return new WebResourceResponse(
                    "text/javascript",
                    "utf-8",
                    200,
                    "OK",
                    headers,
                    new ByteArrayInputStream(patched)
            );
        }

        private byte[] fetchAndPatchMainJs(String urlStr) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept-Encoding", "identity");
                if (conn.getResponseCode() != 200) {
                    return null;
                }
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                    }
                    String body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    String updated = body.replace(MAIN_JS_OLD, MAIN_JS_NEW);
                    return updated.getBytes(StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                return null;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (isExternalUrl(uri)) {
                openInCustomTab(uri.toString());
                return true;
            }
            return false;
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            if (url != null && (url.startsWith("http://127.0.0.1:") || url.startsWith("http://localhost:"))) {
                if (a11yScript != null && !a11yScript.isEmpty()) {
                    view.evaluateJavascript(a11yScript, null);
                }
                updateHubStatus(HubService.runningInDebian
                        ? "أنتي جرافيتي جاهز (بيئة Debian لينكس)"
                        : "أنتي جرافيتي جاهز (الوضع الأساسي)");
            }
        }
    }

    private class HubWebChromeClient extends WebChromeClient {
        @Override
        public void onPermissionRequest(PermissionRequest request) {
            runOnUiThread(() -> {
                Uri origin = request.getOrigin();
                if (origin == null || !isLocalHost(origin.getHost())) {
                    request.deny();
                    return;
                }
                boolean wantsAudio = false;
                for (String res : request.getResources()) {
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)) {
                        wantsAudio = true;
                        break;
                    }
                }
                if (!wantsAudio) {
                    request.deny();
                    return;
                }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED) {
                    request.grant(request.getResources());
                } else {
                    if (pendingWebPermissionRequest != null) {
                        pendingWebPermissionRequest.deny();
                    }
                    pendingWebPermissionRequest = request;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC_FOR_WEB);
                }
            });
        }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
            WebView tempWebView = new WebView(MainActivity.this);
            tempWebView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                    Uri uri = request.getUrl();
                    if (uri != null) {
                        if (isExternalUrl(uri)) {
                            openInCustomTab(uri.toString());
                        } else {
                            webView.loadUrl(uri.toString());
                        }
                    }
                    v.destroy();
                    return true;
                }
            });
            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(tempWebView);
            resultMsg.sendToTarget();
            return true;
        }
    }

    @Override
    public void onBackPressed() {
        if (hubPane.getVisibility() == View.VISIBLE && webView != null && webView.canGoBack()) {
            webView.goBack();
        } else if (hubPane.getVisibility() != View.VISIBLE) {
            selectTab(0);
        } else {
            moveTaskToBack(true);
        }
    }

    @Override
    protected void onDestroy() {
        stopActiveTerminalCommand();
        try {
            unregisterReceiver(hubReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
