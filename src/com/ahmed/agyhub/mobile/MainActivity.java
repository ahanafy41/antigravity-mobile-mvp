package com.ahmed.agyhub.mobile;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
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
import android.text.InputType;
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

import org.json.JSONObject;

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
    private static final int REQ_LOCATION_PERM = 1004;
    private static final int REQ_CAMERA_PERM = 1005;
    private static final int MAX_TERM_LINES = 1500;

    private static final int SETTINGS_MENU = 0;
    private static final int SETTINGS_LINUX = 1;
    private static final int SETTINGS_BRIDGE = 2;
    private static final int SETTINGS_REMOTE = 3;
    private static final int SETTINGS_PERMS = 4;
    private static final int SETTINGS_SERVER = 5;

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

    // Root & First-Run Auto-Setup
    private View tabBar;
    private View mainContentFrame;
    private View setupPane;
    private TextView setupStatusText;
    private Button setupRetryBtn;

    // Top Tabs
    private Button tabHubBtn;
    private Button tabTermBtn;
    private Button tabSettingsBtn;
    private View hubPane;
    private View termPane;
    private View settingsPane;

    // Settings multi-screen stack
    private final View[] settingsScreens = new View[6];
    private int currentSettingsScreen = SETTINGS_MENU;
    private TextView envSummaryText;
    private TextView envLiveStatusText;
    private TextView linuxOutputText;
    private TextView bridgeOutputText;
    private TextView remoteOutputText;
    private TextView permsOutputText;
    private TextView serverLogText;

    // Settings dynamic buttons
    private Button wakeLockBtn;
    private Button bridgeBatteryBtn;
    private Button bridgeNetworkBtn;
    private Button bridgeClipboardBtn;
    private Button bridgeNotifyBtn;
    private Button bridgeIntentsBtn;
    private Button bridgeHardwareBtn;
    private Button micPermBtn;
    private Button locPermBtn;
    private Button camPermBtn;
    private Button writeSettingsPermBtn;
    private Button storagePermBtn;
    private Button batteryPermBtn;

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

        if (!LinuxEnv.isInstalled(this)) {
            showFirstRunSetupAndStart();
        } else {
            enterMainWorkspace(false);
        }
        refreshSettingsState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean nowHasAllFiles = hasAllFilesPermission();
        if (!hadAllFilesPermission && nowHasAllFiles) {
            hadAllFilesPermission = true;
            Toast.makeText(this, "تم تفعيل إذن الملفات، جاري إعادة التشغيل لتفعيل التخزين", Toast.LENGTH_SHORT).show();
            relaunchAppCleanly();
            return;
        }
        hadAllFilesPermission = nowHasAllFiles;
        refreshSettingsState();
    }

    private void enterMainWorkspace(boolean restartService) {
        runOnUiThread(() -> {
            setupPane.setVisibility(View.GONE);
            tabBar.setVisibility(View.VISIBLE);
            mainContentFrame.setVisibility(View.VISIBLE);
            selectTab(0);
            startHubService(restartService);
            if (!restartService && HubService.isRunning() && HubService.activeUrl != null) {
                loadHubIfNeeded(HubService.activeUrl, HubService.runningInDebian);
            }
            refreshSettingsState();
        });
    }

    private void showFirstRunSetupAndStart() {
        setupPane.setVisibility(View.VISIBLE);
        tabBar.setVisibility(View.GONE);
        mainContentFrame.setVisibility(View.GONE);
        setupRetryBtn.setVisibility(View.GONE);
        setupStatusText.setText("في انتظار موافقتك لبدء التجهيز الأولي...");
        showFirstRunWelcomeDialog();
    }

    private void showFirstRunWelcomeDialog() {
        String details = "أهلاً بك في Nexus Shell — بيئة تطوير وذكاء اصطناعي متكاملة على أندرويد بدون روت ومتوافقة بالكامل مع قارئات الشاشة.\n\n"
                + "ماذا سيحدث الآن في التشغيل الأول؟\n"
                + "• تحميل بيئة Debian ARM64 الكاملة (~34 ميجابايت).\n"
                + "• تثبيت حزمة المطورين (13 أداة): Node.js، npm، Python 3، pip، Git، tmux، OpenSSH، SQLite3، jq، unzip، FFmpeg، أدوات البناء GCC/Make، و yt-dlp.\n"
                + "• توليد مفتاح SSH (ed25519) وتجهيز مساحة العمل الداخلية /root/workspace.\n"
                + "• تفعيل جسر أندرويد الرسمي (MCP) للتحكم الآمن في البطارية والشبكة والفلاش والاهتزاز والصوت والموقع والنطق الصوتي والإشعارات.\n\n"
                + "المساحة المطلوبة بعد الفك: حوالي 450 ميجابايت، ويستغرق التجهيز من 2 إلى 4 دقائق حسب سرعة الإنترنت.";

        new AlertDialog.Builder(this)
                .setTitle("مرحباً بك في Nexus Shell")
                .setMessage(details)
                .setCancelable(false)
                .setPositiveButton("ابدأ التثبيت الآن", (d, w) -> startAutoFirstRunInstall())
                .setNegativeButton("تخطي مؤقتاً (الوضع الأساسي)", (d, w) -> enterMainWorkspace(false))
                .show();
    }

    private void startAutoFirstRunInstall() {
        if (envTaskBusy) return;
        envTaskBusy = true;
        runOnUiThread(() -> {
            setupRetryBtn.setVisibility(View.GONE);
            setupStatusText.setText("أهلاً بك في أنتي جرافيتي! جاري تهيئة بيئة Debian وتثبيت حزمة المطورين الـ 13 أداة تلقائياً لأول مرة...");
        });

        new Thread(() -> {
            try {
                LinuxEnv.installDebian(this, msg -> {
                    runOnUiThread(() -> setupStatusText.setText(msg));
                    appendTerminalLine("[تهيئة أولى] " + msg);
                });
                runOnUiThread(() -> setupStatusText.setText(
                        "تم تجهيز بيئة لينكس الكاملة وحزمة الـ 13 أداة بنجاح! جاري فتح أنتي جرافيتي..."
                ));
                loadedUrl = null;
                enterMainWorkspace(true);
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setupStatusText.setText("تعذر إكمال التثبيت التلقائي: " + e.getMessage()
                            + "\nتأكد من الإنترنت والمساحة الفاضية ثم اضغط إعادة المحاولة.");
                    setupRetryBtn.setVisibility(View.VISIBLE);
                });
                appendTerminalLine("[خطأ التهيئة] " + e.getMessage());
            } finally {
                envTaskBusy = false;
            }
        }, "agy-first-run-setup").start();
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

        setupPane = buildFirstRunSetupPane();
        setupPane.setVisibility(View.GONE);
        root.addView(setupPane);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(COLOR_SURFACE);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabBar = bar;

        tabHubBtn = makeTabButton("أنتي جرافيتي", "تبويب واجهة أنتي جرافيتي الرئيسية");
        tabTermBtn = makeTabButton("التيرمينال", "تبويب تيرمينال لينكس وجلسات tmux");
        tabSettingsBtn = makeTabButton("الإعدادات", "تبويب أقسام الإعدادات المنظمة");

        tabHubBtn.setOnClickListener(v -> selectTab(0));
        tabTermBtn.setOnClickListener(v -> selectTab(1));
        tabSettingsBtn.setOnClickListener(v -> {
            selectTab(2);
            showSettingsScreen(SETTINGS_MENU);
        });

        bar.addView(tabHubBtn);
        bar.addView(tabTermBtn);
        bar.addView(tabSettingsBtn);
        root.addView(bar);

        FrameLayout content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        mainContentFrame = content;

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

    private View buildFirstRunSetupPane() {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setGravity(Gravity.CENTER_VERTICAL);
        pane.setPadding(dp(20), dp(24), dp(20), dp(24));
        pane.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        TextView title = new TextView(this);
        title.setText("تجهيز بيئة أنتي جرافيتي الكاملة");
        title.setTextColor(Color.parseColor("#38BDF8"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) {
            title.setAccessibilityHeading(true);
        }
        pane.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("يتم الآن تلقائياً تحميل بيئة Debian ARM64 وتثبيت الـ 13 أداة الأساسية وتوليد مفتاح SSH قبل فتح الواجهة.");
        subtitle.setTextColor(COLOR_MUTED);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(10);
        subtitle.setLayoutParams(subLp);
        pane.addView(subtitle);

        setupStatusText = new TextView(this);
        setupStatusText.setText("جاري بدء التجهيز...");
        setupStatusText.setTextColor(COLOR_TEXT);
        setupStatusText.setBackgroundColor(COLOR_SURFACE);
        setupStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        setupStatusText.setPadding(dp(14), dp(14), dp(14), dp(14));
        setupStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        stLp.topMargin = dp(18);
        setupStatusText.setLayoutParams(stLp);
        pane.addView(setupStatusText);

        setupRetryBtn = makeFullWidthButton("إعادة محاولة التثبيت التلقائي", COLOR_PRIMARY);
        setupRetryBtn.setVisibility(View.GONE);
        setupRetryBtn.setOnClickListener(v -> startAutoFirstRunInstall());
        pane.addView(setupRetryBtn);

        Button skipBtn = makeFullWidthButton("تخطي مؤقتاً وفتح الوضع الأساسي بدون لينكس", COLOR_BTN);
        skipBtn.setOnClickListener(v -> enterMainWorkspace(false));
        pane.addView(skipBtn);

        return pane;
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
        termStatusText.setText("تيرمينال لينكس جاهز في /root/workspace. اسحب للقراءة سطراً بسطر، واضغط على أي سطر لنسخه.");
        termStatusText.setTextColor(COLOR_MUTED);
        termStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        termStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        termStatusText.setPadding(dp(4), dp(4), dp(4), dp(8));
        pane.addView(termStatusText);

        termLines.add("مرحباً بك في تيرمينال Debian لينكس (/root/workspace).");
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
        termInput.setHint("اكتب أمر لينكس هنا (مثل: agy-android battery أو agy-android torch on)");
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
                runTerminalInputCommand(false);
                return true;
            }
            return false;
        });
        pane.addView(termInput);

        LinearLayout actions1 = new LinearLayout(this);
        actions1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams act1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        act1Lp.topMargin = dp(6);
        actions1.setLayoutParams(act1Lp);

        Button runBtn = makeEqualActionButton("تنفيذ", "تنفيذ الأمر المكتوب", COLOR_PRIMARY);
        runBtn.setOnClickListener(v -> runTerminalInputCommand(false));

        Button stopCmdBtn = makeEqualActionButton("إيقاف", "إيقاف الأمر الجاري", COLOR_DANGER);
        stopCmdBtn.setOnClickListener(v -> stopActiveTerminalCommand());

        Button lastOutBtn = makeEqualActionButton("آخر مخرج", "قراءة آخر سطر مخرج", COLOR_SUCCESS);
        lastOutBtn.setOnClickListener(v -> announceLastTerminalOutput());

        Button copyAllBtn = makeEqualActionButton("نسخ الكل", "نسخ كل مخرجات التيرمينال", COLOR_BTN);
        copyAllBtn.setOnClickListener(v -> {
            StringBuilder all = new StringBuilder();
            for (String l : termLines) all.append(l).append('\n');
            copyToClipboard("كل مخرجات التيرمينال", all.toString());
            termStatusText.setText("تم نسخ جميع الأسطر (" + termLines.size() + " سطر).");
        });

        Button clearBtn = makeEqualActionButton("مسح", "مسح شاشة التيرمينال", COLOR_BTN);
        clearBtn.setOnClickListener(v -> {
            termLines.clear();
            termAdapter.notifyDataSetChanged();
            termStatusText.setText("تم مسح شاشة التيرمينال.");
        });

        actions1.addView(runBtn);
        actions1.addView(stopCmdBtn);
        actions1.addView(lastOutBtn);
        actions1.addView(copyAllBtn);
        actions1.addView(clearBtn);
        pane.addView(actions1);

        LinearLayout actions2 = new LinearLayout(this);
        actions2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams act2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        act2Lp.topMargin = dp(4);
        actions2.setLayoutParams(act2Lp);

        Button runTmuxBtn = makeEqualActionButton("تشغيل في tmux", "تشغيل الأمر في جلسة tmux خلفية مستمرة", COLOR_SUCCESS);
        runTmuxBtn.setOnClickListener(v -> runTerminalInputCommand(true));

        Button listTmuxBtn = makeEqualActionButton("جلسات tmux", "عرض جلسات tmux النشطة في الخلفية", COLOR_BTN);
        listTmuxBtn.setOnClickListener(v -> executeDirectTerminalCommand(
                "tmux ls 2>&1 || echo 'لا توجد جلسات tmux نشطة حالياً.'"
        ));

        Button captureTmuxBtn = makeEqualActionButton("قراءة tmux", "عرض آخر مخرجات جلسة tmux الخلفية agy-bg", COLOR_BTN);
        captureTmuxBtn.setOnClickListener(v -> executeDirectTerminalCommand(
                "tmux capture-pane -pt agy-bg -S -40 2>&1 || echo 'جلسة agy-bg غير موجودة.'"
        ));

        actions2.addView(runTmuxBtn);
        actions2.addView(listTmuxBtn);
        actions2.addView(captureTmuxBtn);
        pane.addView(actions2);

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

    /**
     * Multi-screen organized Settings tab:
     * Main Menu (5 clear category cards) + 5 focused sub-screens with Back navigation.
     */
    private View buildSettingsPane() {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Persistent live status banner for screen readers across all Settings sub-screens
        envLiveStatusText = new TextView(this);
        envLiveStatusText.setText("الإعدادات جاهزة. اختر القسم المطلوب.");
        envLiveStatusText.setTextColor(Color.parseColor("#38BDF8"));
        envLiveStatusText.setBackgroundColor(Color.parseColor("#162033"));
        envLiveStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        envLiveStatusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        envLiveStatusText.setPadding(dp(12), dp(8), dp(12), dp(8));
        wrapper.addView(envLiveStatusText);

        FrameLayout stack = new FrameLayout(this);
        stack.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        settingsScreens[SETTINGS_MENU] = buildSettingsMenuScreen();
        settingsScreens[SETTINGS_LINUX] = buildSettingsLinuxScreen();
        settingsScreens[SETTINGS_BRIDGE] = buildSettingsBridgeScreen();
        settingsScreens[SETTINGS_REMOTE] = buildSettingsRemoteScreen();
        settingsScreens[SETTINGS_PERMS] = buildSettingsPermsScreen();
        settingsScreens[SETTINGS_SERVER] = buildSettingsServerScreen();

        for (View s : settingsScreens) {
            stack.addView(s);
        }
        wrapper.addView(stack);
        showSettingsScreen(SETTINGS_MENU);
        return wrapper;
    }

    private View buildSettingsMenuScreen() {
        ScrollView scroll = makeSubScroll();
        LinearLayout col = makeSubColumn();

        col.addView(makeSectionHeading("أقسام الإعدادات"));

        envSummaryText = new TextView(this);
        envSummaryText.setTextColor(COLOR_MUTED);
        envSummaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        envSummaryText.setPadding(dp(4), dp(4), dp(4), dp(10));
        col.addView(envSummaryText);

        Button b1 = makeMenuCategoryButton("1. بيئة لينكس وحزمة المطورين (13 أداة)");
        b1.setOnClickListener(v -> showSettingsScreen(SETTINGS_LINUX));
        col.addView(b1);

        Button b2 = makeMenuCategoryButton("2. جسر أندرويد (MCP / الهاردوير والصوت والموقع)");
        b2.setOnClickListener(v -> showSettingsScreen(SETTINGS_BRIDGE));
        col.addView(b2);

        Button b3 = makeMenuCategoryButton("3. الربط السحابي (Remote MCP و SSH / VPS)");
        b3.setOnClickListener(v -> showSettingsScreen(SETTINGS_REMOTE));
        col.addView(b3);

        Button b4 = makeMenuCategoryButton("4. الصلاحيات والطاقة (WakeLock، الموقع، الميكروفون، الملفات)");
        b4.setOnClickListener(v -> showSettingsScreen(SETTINGS_PERMS));
        col.addView(b4);

        Button b5 = makeMenuCategoryButton("5. التحكم في الخادم والسجلات (hub.log)");
        b5.setOnClickListener(v -> showSettingsScreen(SETTINGS_SERVER));
        col.addView(b5);

        scroll.addView(col);
        return scroll;
    }

    private View buildSettingsLinuxScreen() {
        ScrollView scroll = makeSubScroll();
        LinearLayout col = makeSubColumn();
        col.addView(makeSubScreenHeader("بيئة لينكس وحزمة المطورين"));

        Button checkToolkitBtn = makeFullWidthButton("فحص حالة الـ 13 أداة + agy-android", COLOR_PRIMARY);
        checkToolkitBtn.setOnClickListener(v -> {
            setEnvLiveStatus("جاري فحص حالة جميع الأدوات الـ 13...");
            new Thread(() -> {
                String report = LinuxEnv.checkCoreToolkit(this);
                setEnvLiveStatus("اكتمل فحص الأدوات.");
                runOnUiThread(() -> linuxOutputText.setText(report));
            }, "agy-check-toolkit").start();
        });
        col.addView(checkToolkitBtn);

        Button completeToolkitBtn = makeFullWidthButton("تثبيت / استكمال النواقص من الـ 13 أداة", COLOR_SUCCESS);
        completeToolkitBtn.setOnClickListener(v -> runQuickLinuxTool(
                "استكمال حزمة الـ 13 أداة",
                LinuxEnv.buildFullToolkitInstallCommand() + " && echo 'اكتمل فحص واستكمال الـ 13 أداة.'",
                linuxOutputText
        ));
        col.addView(completeToolkitBtn);

        Button cleanCacheBtn = makeFullWidthButton("تنظيف كاش apt و pip لتوفير المساحة", COLOR_BTN);
        cleanCacheBtn.setOnClickListener(v -> runQuickLinuxTool(
                "تنظيف الكاش",
                "apt-get clean && rm -rf /var/lib/apt/lists/* /root/.cache/pip && echo 'تم تنظيف الكاش بنجاح.'",
                linuxOutputText
        ));
        col.addView(cleanCacheBtn);

        Button reinstallBtn = makeFullWidthButton("إعادة تثبيت بيئة Debian والـ 13 أداة من الصفر", COLOR_BTN);
        reinstallBtn.setOnClickListener(v -> startManualDebianReinstallTask());
        col.addView(reinstallBtn);

        Button deleteBtn = makeFullWidthButton("حذف بيئة Debian (مع الحفاظ على حسابك ومفاتيح SSH)", COLOR_DANGER);
        deleteBtn.setOnClickListener(v -> startDeleteDebianTask());
        col.addView(deleteBtn);

        linuxOutputText = makeOutputBox("نتيجة فحص الأدوات ستظهر هنا.");
        col.addView(linuxOutputText);

        scroll.addView(col);
        return scroll;
    }

    private View buildSettingsBridgeScreen() {
        ScrollView scroll = makeSubScroll();
        LinearLayout col = makeSubColumn();
        col.addView(makeSubScreenHeader("جسر أندرويد الرسمي (MCP / Termux:API)"));

        bridgeBatteryBtn = makeFullWidthButton("صلاحية البطارية", COLOR_BTN);
        bridgeBatteryBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_BATTERY, "قراءة البطارية"));
        col.addView(bridgeBatteryBtn);

        bridgeNetworkBtn = makeFullWidthButton("صلاحية الشبكة", COLOR_BTN);
        bridgeNetworkBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_NETWORK, "قراءة الشبكة"));
        col.addView(bridgeNetworkBtn);

        bridgeClipboardBtn = makeFullWidthButton("صلاحية الحافظة", COLOR_BTN);
        bridgeClipboardBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_CLIPBOARD, "الحافظة"));
        col.addView(bridgeClipboardBtn);

        bridgeNotifyBtn = makeFullWidthButton("صلاحية الإشعارات المحلية", COLOR_BTN);
        bridgeNotifyBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_NOTIFY, "الإشعارات المحلية"));
        col.addView(bridgeNotifyBtn);

        bridgeIntentsBtn = makeFullWidthButton("صلاحية فتح الروابط والملفات (Intents)", COLOR_BTN);
        bridgeIntentsBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_INTENTS, "فتح الروابط والملفات"));
        col.addView(bridgeIntentsBtn);

        bridgeHardwareBtn = makeFullWidthButton("صلاحية الهاردوير والصوت والموقع (فلاش، اهتزاز، GPS، TTS، صوت)", COLOR_BTN);
        bridgeHardwareBtn.setOnClickListener(v -> toggleBridgeCap(AndroidBridgeServer.PREF_HARDWARE, "الهاردوير والصوت والموقع"));
        col.addView(bridgeHardwareBtn);

        Button testBridgeBtn = makeFullWidthButton("اختبار جسر أندرويد (بطارية + شبكة + صوت + اهتزاز + Toast)", COLOR_SUCCESS);
        testBridgeBtn.setOnClickListener(v -> testAndroidBridge());
        col.addView(testBridgeBtn);

        bridgeOutputText = makeOutputBox("نتيجة اختبار جسر أندرويد ستظهر هنا.");
        col.addView(bridgeOutputText);

        scroll.addView(col);
        return scroll;
    }

    private View buildSettingsRemoteScreen() {
        ScrollView scroll = makeSubScroll();
        LinearLayout col = makeSubColumn();
        col.addView(makeSubScreenHeader("الربط السحابي (Remote MCP و SSH / VPS)"));

        Button addRemoteMcpBtn = makeFullWidthButton("إضافة سيرفر Remote MCP (HTTP)", COLOR_PRIMARY);
        addRemoteMcpBtn.setOnClickListener(v -> showAddRemoteMcpDialog());
        col.addView(addRemoteMcpBtn);

        Button listMcpBtn = makeFullWidthButton("عرض وحذف سيرفرات MCP المسجلة", COLOR_BTN);
        listMcpBtn.setOnClickListener(v -> showManageMcpDialog());
        col.addView(listMcpBtn);

        Button copySshKeyBtn = makeFullWidthButton("نسخ مفتاح SSH العام (ed25519) للـ VPS و GitHub", COLOR_SUCCESS);
        copySshKeyBtn.setOnClickListener(v -> copyOrGenerateSshKey());
        col.addView(copySshKeyBtn);

        Button addVpsBtn = makeFullWidthButton("إضافة اختصار سيرفر VPS إلى ~/.ssh/config", COLOR_BTN);
        addVpsBtn.setOnClickListener(v -> showAddVpsDialog());
        col.addView(addVpsBtn);

        Button viewVpsBtn = makeFullWidthButton("عرض اختصارات VPS المحفوظة", COLOR_BTN);
        viewVpsBtn.setOnClickListener(v -> {
            String cfg = LinuxEnv.readSshConfig(this);
            remoteOutputText.setText(cfg);
            setEnvLiveStatus("تم عرض اختصارات SSH/VPS.");
        });
        col.addView(viewVpsBtn);

        remoteOutputText = makeOutputBox("مفتاح SSH واختصارات VPS ستظهر هنا.");
        col.addView(remoteOutputText);

        scroll.addView(col);
        return scroll;
    }

    private View buildSettingsPermsScreen() {
        ScrollView scroll = makeSubScroll();
        LinearLayout col = makeSubColumn();
        col.addView(makeSubScreenHeader("الصلاحيات والطاقة"));

        wakeLockBtn = makeFullWidthButton("WakeLock: جاري الفحص...", COLOR_PRIMARY);
        wakeLockBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, HubService.class);
            i.setAction(HubService.ACTION_TOGGLE_WAKELOCK);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            boolean next = !HubService.isWakeLockPreferred(this);
            setEnvLiveStatus(next ? "تم تفعيل WakeLock للاستمرارية 24/7." : "تم إيقاف WakeLock مؤقتاً.");
            wakeLockBtn.postDelayed(this::refreshSettingsState, 300);
        });
        col.addView(wakeLockBtn);

        batteryPermBtn = makeFullWidthButton("استثناء التطبيق من تحسين البطارية", COLOR_BTN);
        batteryPermBtn.setOnClickListener(v -> openBatteryOptimizationSettings());
        col.addView(batteryPermBtn);

        micPermBtn = makeFullWidthButton("صلاحية الميكروفون (للمحادثة المباشرة)", COLOR_BTN);
        micPermBtn.setOnClickListener(v -> requestMicrophonePermission());
        col.addView(micPermBtn);

        locPermBtn = makeFullWidthButton("صلاحية الموقع الجغرافي (GPS)", COLOR_BTN);
        locPermBtn.setOnClickListener(v -> requestLocationPermission());
        col.addView(locPermBtn);

        camPermBtn = makeFullWidthButton("صلاحية الكاميرا (التقاط الصور)", COLOR_BTN);
        camPermBtn.setOnClickListener(v -> requestCameraPermission());
        col.addView(camPermBtn);

        writeSettingsPermBtn = makeFullWidthButton("صلاحية تعديل سطوع الشاشة (WRITE_SETTINGS)", COLOR_BTN);
        writeSettingsPermBtn.setOnClickListener(v -> openWriteSettingsPermission());
        col.addView(writeSettingsPermBtn);

        storagePermBtn = makeFullWidthButton("صلاحية الوصول لملفات الموبايل وكارت الميموري", COLOR_BTN);
        storagePermBtn.setOnClickListener(v -> requestAllFilesPermission());
        col.addView(storagePermBtn);

        Button testSdBtn = makeFullWidthButton("اختبار القراءة والكتابة على /sdcard و /ext_sd", COLOR_SUCCESS);
        testSdBtn.setOnClickListener(v -> {
            setEnvLiveStatus("جاري اختبار القراءة والكتابة على الذاكرة وكارت الميموري...");
            new Thread(() -> {
                String result = LinuxEnv.testSdcardAccess(this);
                setEnvLiveStatus("اكتمل اختبار التخزين.");
                runOnUiThread(() -> permsOutputText.setText(result));
            }, "agy-test-sd").start();
        });
        col.addView(testSdBtn);

        Button notifPermBtn = makeFullWidthButton("إعدادات إشعارات التطبيق", COLOR_BTN);
        notifPermBtn.setOnClickListener(v -> openAppNotificationSettings());
        col.addView(notifPermBtn);

        permsOutputText = makeOutputBox("نتيجة اختبار التخزين والصلاحيات ستظهر هنا.");
        col.addView(permsOutputText);

        scroll.addView(col);
        return scroll;
    }

    private View buildSettingsServerScreen() {
        ScrollView scroll = makeSubScroll();
        LinearLayout col = makeSubColumn();
        col.addView(makeSubScreenHeader("التحكم في الخادم والسجلات"));

        Button restartHubBtn = makeFullWidthButton("إعادة تشغيل خادم أنتي جرافيتي", COLOR_PRIMARY);
        restartHubBtn.setOnClickListener(v -> {
            loadedUrl = null;
            startHubService(true);
            updateHubStatus("جاري إعادة تشغيل الخادم...");
            setEnvLiveStatus("تم طلب إعادة تشغيل الخادم.");
            selectTab(0);
        });
        col.addView(restartHubBtn);

        Button relaunchAppBtn = makeFullWidthButton("إعادة تشغيل التطبيق بالكامل (لتحديث الصلاحيات)", COLOR_BTN);
        relaunchAppBtn.setOnClickListener(v -> relaunchAppCleanly());
        col.addView(relaunchAppBtn);

        Button stopHubBtn = makeFullWidthButton("إيقاف الخادم وإغلاق التطبيق بالكامل", COLOR_DANGER);
        stopHubBtn.setOnClickListener(v -> {
            stopActiveTerminalCommand();
            stopService(new Intent(this, HubService.class));
            finish();
        });
        col.addView(stopHubBtn);

        Button showLogBtn = makeFullWidthButton("تحديث ونسخ سجل الخادم (hub.log)", COLOR_SUCCESS);
        showLogBtn.setOnClickListener(v -> {
            String logText = readHubLogTail(50);
            serverLogText.setText(logText);
            copyToClipboard("سجل خادم أنتي جرافيتي", logText);
            setEnvLiveStatus("تم تحديث ونسخ سجل الخادم.");
        });
        col.addView(showLogBtn);

        serverLogText = makeOutputBox("اضغط تحديث السجل لعرض آخر مخرجات الخادم.");
        col.addView(serverLogText);

        scroll.addView(col);
        return scroll;
    }

    private void showSettingsScreen(int screenIndex) {
        currentSettingsScreen = screenIndex;
        for (int i = 0; i < settingsScreens.length; i++) {
            if (settingsScreens[i] != null) {
                settingsScreens[i].setVisibility(i == screenIndex ? View.VISIBLE : View.GONE);
            }
        }
        refreshSettingsState();
    }

    private View makeSubScreenHeader(String title) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);

        Button backBtn = makeFullWidthButton("رجوع إلى قائمة الإعدادات", COLOR_SURFACE);
        backBtn.setOnClickListener(v -> showSettingsScreen(SETTINGS_MENU));
        header.addView(backBtn);

        header.addView(makeSectionHeading(title));
        return header;
    }

    private ScrollView makeSubScroll() {
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        return sv;
    }

    private LinearLayout makeSubColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(8), dp(12), dp(24));
        return col;
    }

    private Button makeMenuCategoryButton(String label) {
        Button btn = makeFullWidthButton(label, COLOR_SURFACE);
        btn.setMinHeight(dp(58));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        return btn;
    }

    private TextView makeOutputBox(String initial) {
        TextView tv = new TextView(this);
        tv.setBackgroundColor(Color.parseColor("#020617"));
        tv.setTextColor(Color.parseColor("#CBD5E1"));
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setPadding(dp(10), dp(10), dp(10), dp(10));
        tv.setTextIsSelectable(true);
        tv.setText(initial);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(10);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void toggleBridgeCap(String prefKey, String arabicLabel) {
        boolean next = !AndroidBridgeServer.isCapabilityEnabled(this, prefKey);
        AndroidBridgeServer.setCapabilityEnabled(this, prefKey, next);
        setEnvLiveStatus(arabicLabel + ": " + (next ? "مفعّل الآن" : "معطّل الآن"));
        refreshSettingsState();
    }

    private void testAndroidBridge() {
        setEnvLiveStatus("جاري اختبار جسر أندرويد (بطارية + شبكة + صوت + اهتزاز + Toast)...");
        new Thread(() -> {
            AndroidBridgeServer b = HubService.activeBridge;
            if (b == null || b.getPort() <= 0) {
                setEnvLiveStatus("جسر أندرويد غير شغال حالياً. أعد تشغيل الخادم.");
                return;
            }
            try {
                JSONObject bat = b.invokeTool("android_battery_status", new JSONObject());
                JSONObject net = b.invokeTool("android_network_status", new JSONObject());
                JSONObject vol = b.invokeTool("android_volume", new JSONObject().put("stream", "media"));
                JSONObject vib = b.invokeTool("android_vibrate", new JSONObject().put("duration_ms", 120));
                JSONObject tst = b.invokeTool("android_toast",
                        new JSONObject().put("message", "اختبار جسر أندرويد v0.4.0 نجح!"));
                String report = "منفذ MCP: " + b.getMcpUrl()
                        + "\nالبطارية: " + bat.toString()
                        + "\nالشبكة: " + net.toString()
                        + "\nصوت الوسائط: " + vol.toString()
                        + "\nالاهتزاز: " + vib.toString()
                        + "\nToast: " + tst.toString();
                setEnvLiveStatus("نجح اختبار جسر أندرويد على المنفذ " + b.getPort());
                runOnUiThread(() -> bridgeOutputText.setText(report));
            } catch (Exception e) {
                setEnvLiveStatus("خطأ في اختبار الجسر: " + e.getMessage());
            }
        }, "agy-test-bridge").start();
    }

    private void showAddRemoteMcpDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(12), dp(16), dp(8));

        EditText nameIn = new EditText(this);
        nameIn.setHint("اسم السيرفر (مثلاً: vps-tools)");
        nameIn.setSingleLine(true);

        EditText urlIn = new EditText(this);
        urlIn.setHint("الرابط (مثلاً: https://example.com/mcp)");
        urlIn.setSingleLine(true);
        urlIn.setInputType(InputType.TYPE_TEXT_VARIATION_URI);

        EditText headerIn = new EditText(this);
        headerIn.setHint("الترويسة أو التوكن اختياري (مثلاً: Bearer TOKEN)");
        headerIn.setSingleLine(true);

        layout.addView(nameIn);
        layout.addView(urlIn);
        layout.addView(headerIn);

        new AlertDialog.Builder(this)
                .setTitle("إضافة Remote MCP Server")
                .setView(layout)
                .setPositiveButton("حفظ وتفعيل", (d, w) -> {
                    try {
                        McpConfigManager.addRemoteHttpServer(
                                this,
                                nameIn.getText().toString(),
                                urlIn.getText().toString(),
                                headerIn.getText().toString()
                        );
                        setEnvLiveStatus("تم حفظ سيرفر Remote MCP. جاري إعادة تشغيل الخادم لتفعيله...");
                        loadedUrl = null;
                        startHubService(true);
                    } catch (Exception e) {
                        setEnvLiveStatus("فشل الحفظ: " + e.getMessage());
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showManageMcpDialog() {
        List<McpConfigManager.McpEntry> entries = McpConfigManager.listServers(this);
        if (entries.isEmpty()) {
            setEnvLiveStatus("لا توجد سيرفرات MCP مسجلة حالياً.");
            return;
        }
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            McpConfigManager.McpEntry e = entries.get(i);
            labels[i] = e.name + " -> " + e.serverUrl;
        }
        new AlertDialog.Builder(this)
                .setTitle("سيرفرات MCP المسجلة (اضغط على أي سيرفر خارجي لحذفه)")
                .setItems(labels, (d, which) -> {
                    McpConfigManager.McpEntry chosen = entries.get(which);
                    if (McpConfigManager.BRIDGE_SERVER_NAME.equals(chosen.name)) {
                        setEnvLiveStatus("سيرفر android-bridge أساسي؛ يمكنك التحكم بصلاحياته من قسم جسر أندرويد.");
                        return;
                    }
                    McpConfigManager.removeServer(this, chosen.name);
                    setEnvLiveStatus("تم حذف سيرفر MCP: " + chosen.name + ". أعد تشغيل الخادم للتطبيق.");
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void copyOrGenerateSshKey() {
        String pub = LinuxEnv.readPublicSshKey(this);
        if (pub != null && !pub.isEmpty()) {
            copyToClipboard("مفتاح SSH العام", pub);
            remoteOutputText.setText("المفتاح العام (id_ed25519.pub):\n" + pub);
            setEnvLiveStatus("تم نسخ مفتاح SSH العام إلى الحافظة.");
            return;
        }
        setEnvLiveStatus("جاري توليد مفتاح SSH جديد (ed25519)...");
        new Thread(() -> {
            String msg = LinuxEnv.generateSshKeyIfMissing(this);
            String generated = LinuxEnv.readPublicSshKey(this);
            runOnUiThread(() -> {
                if (generated != null && !generated.isEmpty()) {
                    copyToClipboard("مفتاح SSH العام", generated);
                    remoteOutputText.setText("المفتاح العام (id_ed25519.pub):\n" + generated);
                    setEnvLiveStatus("تم توليد ونسخ مفتاح SSH العام إلى الحافظة.");
                } else {
                    remoteOutputText.setText(msg);
                    setEnvLiveStatus(msg);
                }
            });
        }, "agy-ssh-gen").start();
    }

    private void showAddVpsDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(12), dp(16), dp(8));

        EditText aliasIn = new EditText(this);
        aliasIn.setHint("الاسم المختصر (مثلاً: myvps)");
        aliasIn.setSingleLine(true);

        EditText hostIn = new EditText(this);
        hostIn.setHint("عنوان السيرفر أو IP");
        hostIn.setSingleLine(true);

        EditText userIn = new EditText(this);
        userIn.setHint("اسم المستخدم (مثلاً: root)");
        userIn.setSingleLine(true);

        EditText portIn = new EditText(this);
        portIn.setHint("المنفذ (الافتراضي: 22)");
        portIn.setText("22");
        portIn.setSingleLine(true);
        portIn.setInputType(InputType.TYPE_CLASS_NUMBER);

        layout.addView(aliasIn);
        layout.addView(hostIn);
        layout.addView(userIn);
        layout.addView(portIn);

        new AlertDialog.Builder(this)
                .setTitle("إضافة اختصار سيرفر VPS")
                .setView(layout)
                .setPositiveButton("حفظ", (d, w) -> {
                    String alias = aliasIn.getText().toString().trim();
                    String host = hostIn.getText().toString().trim();
                    String user = userIn.getText().toString().trim();
                    int port = 22;
                    try {
                        port = Integer.parseInt(portIn.getText().toString().trim());
                    } catch (NumberFormatException ignored) {
                    }
                    if (alias.isEmpty() || host.isEmpty() || user.isEmpty()) {
                        setEnvLiveStatus("يرجى إدخال الاسم المختصر وعنوان السيرفر واسم المستخدم.");
                        return;
                    }
                    try {
                        LinuxEnv.addVpsHostConfig(this, alias, host, user, port);
                        setEnvLiveStatus("تم حفظ اختصار VPS باسم " + alias + ". للاتصال من التيرمينال اكتب: ssh " + alias);
                        remoteOutputText.setText(LinuxEnv.readSshConfig(this));
                    } catch (IOException e) {
                        setEnvLiveStatus("فشل حفظ الإعداد: " + e.getMessage());
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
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
                    ? (HubService.runningInDebian ? "Debian لينكس" : "الوضع الأساسي")
                    : "قيد التشغيل";
            String bridgeInfo = (HubService.activeBridge != null && HubService.activeBridge.getPort() > 0)
                    ? "شغال (18 أداة MCP، منفذ " + HubService.activeBridge.getPort() + ")" : "غير متصل";

            if (debianReady) {
                envSummaryText.setText("البيئة: " + serverMode + " | الجسر: " + bridgeInfo);
                new Thread(() -> {
                    long mb = LinuxEnv.getDiskUsageMb(LinuxEnv.getRootfsDir(this));
                    runOnUiThread(() -> envSummaryText.setText(
                            "البيئة: " + serverMode + " (" + mb + " ميجا) | الجسر: " + bridgeInfo
                    ));
                }).start();
            } else {
                envSummaryText.setText("البيئة: Debian غير مثبتة | الخادم: " + serverMode);
            }

            boolean wlOn = HubService.isWakeLockPreferred(this);
            wakeLockBtn.setText("WakeLock (تشغيل 24/7 في الخلفية): "
                    + (wlOn ? "مفعّل (اضغط للإيقاف المؤقت)" : "متوقف (اضغط للتشغيل)"));

            bridgeBatteryBtn.setText("البطارية: "
                    + (AndroidBridgeServer.isCapabilityEnabled(this, AndroidBridgeServer.PREF_BATTERY) ? "مفعّل" : "معطّل"));
            bridgeNetworkBtn.setText("الشبكة: "
                    + (AndroidBridgeServer.isCapabilityEnabled(this, AndroidBridgeServer.PREF_NETWORK) ? "مفعّل" : "معطّل"));
            bridgeClipboardBtn.setText("الحافظة: "
                    + (AndroidBridgeServer.isCapabilityEnabled(this, AndroidBridgeServer.PREF_CLIPBOARD) ? "مفعّل" : "معطّل"));
            bridgeNotifyBtn.setText("الإشعارات المحلية: "
                    + (AndroidBridgeServer.isCapabilityEnabled(this, AndroidBridgeServer.PREF_NOTIFY) ? "مفعّل" : "معطّل"));
            bridgeIntentsBtn.setText("فتح الروابط والملفات: "
                    + (AndroidBridgeServer.isCapabilityEnabled(this, AndroidBridgeServer.PREF_INTENTS) ? "مفعّل" : "معطّل"));
            bridgeHardwareBtn.setText("الهاردوير والصوت والموقع (فلاش، اهتزاز، GPS، TTS، صوت): "
                    + (AndroidBridgeServer.isCapabilityEnabled(this, AndroidBridgeServer.PREF_HARDWARE) ? "مفعّل" : "معطّل"));

            boolean micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
            micPermBtn.setText("صلاحية الميكروفون: " + (micOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean locOk = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
            locPermBtn.setText("صلاحية الموقع الجغرافي (GPS): " + (locOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean camOk = checkSelfPermission(Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED;
            camPermBtn.setText("صلاحية الكاميرا (CAMERA): " + (camOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean wsOk = Settings.System.canWrite(this);
            writeSettingsPermBtn.setText("صلاحية تعديل سطوع الشاشة: " + (wsOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean storageOk = hasAllFilesPermission();
            storagePermBtn.setText("صلاحية الملفات (/sdcard و /ext_sd): "
                    + (storageOk ? "ممنوحة" : "غير ممنوحة (اضغط للتفعيل)"));

            boolean batteryOk = isBatteryOptimizationIgnored();
            batteryPermBtn.setText("استثناء تحسين البطارية: "
                    + (batteryOk ? "مفعّل" : "غير مفعّل (اضغط للتفعيل)"));
        });
    }

    private void startManualDebianReinstallTask() {
        if (envTaskBusy) {
            setEnvLiveStatus("هناك عملية قيد التنفيذ بالفعل، يرجى الانتظار.");
            return;
        }
        envTaskBusy = true;
        setEnvLiveStatus("بدأ إعادة تثبيت بيئة Debian والـ 13 أداة...");

        new Thread(() -> {
            try {
                LinuxEnv.installDebian(this, msg -> {
                    setEnvLiveStatus(msg);
                    appendTerminalLine("[إعداد Debian] " + msg);
                });
                setEnvLiveStatus("تم التثبيت بنجاح! جاري إعادة تشغيل الخادم داخل لينكس...");
                loadedUrl = null;
                startHubService(true);
            } catch (Exception e) {
                setEnvLiveStatus("فشل التثبيت: " + e.getMessage());
                appendTerminalLine("[خطأ Debian] " + e.getMessage());
            } finally {
                envTaskBusy = false;
                refreshSettingsState();
            }
        }, "agy-debian-reinstall").start();
    }

    private void startDeleteDebianTask() {
        if (envTaskBusy) {
            setEnvLiveStatus("يرجى انتظار انتهاء العملية الحالية أولاً.");
            return;
        }
        envTaskBusy = true;
        setEnvLiveStatus("جاري حذف بيئة Debian مع الحفاظ على حسابك ومفاتيح SSH...");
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

    private void runQuickLinuxTool(String label, String bashCmd, TextView targetBox) {
        if (!LinuxEnv.isInstalled(this)) {
            setEnvLiveStatus("بيئة Debian غير مثبتة بعد.");
            return;
        }
        if (envTaskBusy) {
            setEnvLiveStatus("هناك عملية أخرى قيد التنفيذ، انتظر حتى تنتهي.");
            return;
        }
        envTaskBusy = true;
        setEnvLiveStatus("جاري تنفيذ: " + label + "...");
        appendTerminalLine("$ " + bashCmd);

        new Thread(() -> {
            StringBuilder outBuf = new StringBuilder();
            try {
                int code = LinuxEnv.runCommandBlocking(this, bashCmd, line -> {
                    appendTerminalLine(line);
                    if (outBuf.length() < 8000) outBuf.append(line).append('\n');
                });
                final String finalOut = outBuf.toString().trim();
                runOnUiThread(() -> {
                    if (targetBox != null && !finalOut.isEmpty()) {
                        targetBox.setText(finalOut);
                    }
                });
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

    private void runTerminalInputCommand(boolean inTmux) {
        String cmd = termInput.getText().toString().trim();
        if (cmd.isEmpty()) return;
        termInput.setText("");

        if (inTmux) {
            String escaped = cmd.replace("'", "'\\''");
            String tmuxCmd = "if tmux has-session -t agy-bg 2>/dev/null; then "
                    + "tmux send-keys -t agy-bg '" + escaped + "' Enter; "
                    + "else tmux new-session -d -s agy-bg -c /root/workspace \"bash -lc '" + escaped + "; exec bash'\"; fi "
                    + "&& echo 'تم إرسال الأمر إلى جلسة tmux الخلفية (agy-bg).'";
            executeDirectTerminalCommand(tmuxCmd);
        } else {
            executeDirectTerminalCommand(cmd);
        }
    }

    private void executeDirectTerminalCommand(String cmd) {
        if (!LinuxEnv.isInstalled(this)) {
            termStatusText.setText("بيئة Debian غير مثبتة بعد.");
            appendTerminalLine("تنبيه: يرجى تثبيت بيئة Debian من الإعدادات أولاً.");
            return;
        }
        if (activeTermProcess != null) {
            termStatusText.setText("هناك أمر قيد التشغيل، أوقفه أولاً أو انتظر انتهاءه.");
            return;
        }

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

    private void requestLocationPermission() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            setEnvLiveStatus("صلاحية الموقع الجغرافي (GPS) ممنوحة بالفعل.");
            return;
        }
        requestPermissions(
                new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                },
                REQ_LOCATION_PERM
        );
    }

    private void requestCameraPermission() {
        if (checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            setEnvLiveStatus("صلاحية الكاميرا ممنوحة بالفعل.");
            return;
        }
        requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERM);
    }

    private void openWriteSettingsPermission() {
        if (Settings.System.canWrite(this)) {
            setEnvLiveStatus("صلاحية تعديل سطوع الشاشة ممنوحة بالفعل.");
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            setEnvLiveStatus("تعذر فتح إعدادات تعديل النظام.");
        }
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
            if (granted) req.grant(req.getResources());
            else req.deny();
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
                ? "تم الاتصال بالخادم (Debian لينكس + جسر أندرويد)، جاري التحميل..."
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
        for (String l : lines) sb.append(l).append('\n');
        return sb.length() == 0 ? "السجل فارغ." : sb.toString();
    }

    private String readAssetText(String name) {
        try (InputStream is = getAssets().open(name);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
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
        lp.topMargin = dp(12);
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
                if (patched == null) return null;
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
                if (conn.getResponseCode() != 200) return null;
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                    String body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    String updated = body.replace(MAIN_JS_OLD, MAIN_JS_NEW);
                    return updated.getBytes(StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                return null;
            } finally {
                if (conn != null) conn.disconnect();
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
                        ? "أنتي جرافيتي جاهز (Debian لينكس + جسر أندرويد)"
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
        if (setupPane.getVisibility() == View.VISIBLE) {
            moveTaskToBack(true);
        } else if (settingsPane.getVisibility() == View.VISIBLE && currentSettingsScreen != SETTINGS_MENU) {
            showSettingsScreen(SETTINGS_MENU);
        } else if (hubPane.getVisibility() == View.VISIBLE && webView != null && webView.canGoBack()) {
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
