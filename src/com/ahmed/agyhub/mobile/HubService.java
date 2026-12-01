package com.ahmed.agyhub.mobile;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class HubService extends Service {

    public static final String ACTION_HUB_READY = "com.ahmed.agyhub.mobile.ACTION_HUB_READY";
    public static final String ACTION_HUB_ERROR = "com.ahmed.agyhub.mobile.ACTION_HUB_ERROR";
    public static final String ACTION_AUTH_URL = "com.ahmed.agyhub.mobile.ACTION_AUTH_URL";
    public static final String ACTION_STOP = "com.ahmed.agyhub.mobile.ACTION_STOP";
    public static final String ACTION_RESTART = "com.ahmed.agyhub.mobile.ACTION_RESTART";
    public static final String ACTION_TOGGLE_WAKELOCK = "com.ahmed.agyhub.mobile.ACTION_TOGGLE_WAKELOCK";
    public static final String ACTION_SET_WAKELOCK = "com.ahmed.agyhub.mobile.ACTION_SET_WAKELOCK";

    public static final String EXTRA_PORT = "port";
    public static final String EXTRA_MESSAGE = "message";
    public static final String EXTRA_URL = "url";
    public static final String EXTRA_LINUX_MODE = "linux_mode";
    public static final String EXTRA_ENABLED = "enabled";

    private static final String PREFS_NAME = "agy_service_prefs";
    private static final String PREF_WAKELOCK = "wakelock_enabled";
    private static final String CHANNEL_ID = "agy_hub_channel";
    private static final int NOTIF_ID = 4410;
    private static final int PORT_START = 4410;
    private static final int PORT_END = 4430;
    private static final long MAX_LOG_BYTES = 512 * 1024;

    private static final Pattern GOOGLE_AUTH_PATTERN =
            Pattern.compile("https://accounts\\.google\\.com/[^\\s\"'<>)]+");
    private static final Pattern HUB_TOKEN_URL_PATTERN =
            Pattern.compile("http://(?:localhost|127\\.0\\.0\\.1):(\\d+)/#t=[a-fA-F0-9]+");

    public static volatile boolean running = false;
    public static volatile int activePort = -1;
    public static volatile String activeUrl = null;
    public static volatile boolean runningInDebian = false;
    public static volatile boolean wakeLockActive = false;
    public static volatile AndroidBridgeServer activeBridge = null;

    private volatile boolean stopping = false;
    private volatile Process hubProcess;
    private Thread logThread;
    private Thread pollThread;
    private PowerManager.WakeLock wakeLock;
    private AndroidBridgeServer bridgeServer;
    private final Deque<String> recentLines = new ArrayDeque<>(40);

    public static boolean isRunning() {
        return running && activePort > 0 && activeUrl != null;
    }

    public static boolean isWakeLockPreferred(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(PREF_WAKELOCK, true);
    }

    public static void setWakeLockPreferred(Context ctx, boolean enabled) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        sp.edit().putBoolean(PREF_WAKELOCK, enabled).apply();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        ensureBridgeStarted();
        applyWakeLockPreference();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null && ACTION_TOGGLE_WAKELOCK.equals(intent.getAction())) {
            boolean next = !isWakeLockPreferred(this);
            setWakeLockPreferred(this, next);
            applyWakeLockPreference();
            updateNotification(buildStatusSummary());
            sendStateRefresh();
            return START_STICKY;
        }

        if (intent != null && ACTION_SET_WAKELOCK.equals(intent.getAction())) {
            boolean enabled = intent.getBooleanExtra(EXTRA_ENABLED, true);
            setWakeLockPreferred(this, enabled);
            applyWakeLockPreference();
            updateNotification(buildStatusSummary());
            sendStateRefresh();
            return START_STICKY;
        }

        ensureBridgeStarted();
        applyWakeLockPreference();

        Notification notif = buildNotification(buildStatusSummary());
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIF_ID, notif);
        }

        if (intent != null && ACTION_RESTART.equals(intent.getAction())) {
            stopCurrentProcess();
            startHubProcess();
            return START_STICKY;
        }

        if (hubProcess == null || !isProcessAlive(hubProcess)) {
            startHubProcess();
        } else if (isRunning()) {
            sendReadyBroadcast(activePort, activeUrl, runningInDebian);
        }

        return START_STICKY;
    }

    private void ensureBridgeStarted() {
        if (bridgeServer == null) {
            bridgeServer = new AndroidBridgeServer(this);
        }
        if (bridgeServer.getPort() <= 0 && bridgeServer.start()) {
            activeBridge = bridgeServer;
            LinuxEnv.writeBridgeEnvFile(this, bridgeServer.getPort(), bridgeServer.getAuthToken());
            McpConfigManager.upsertAndroidBridge(this, bridgeServer.getMcpUrl(), bridgeServer.getAuthToken());
        } else if (bridgeServer.getPort() > 0) {
            activeBridge = bridgeServer;
            LinuxEnv.writeBridgeEnvFile(this, bridgeServer.getPort(), bridgeServer.getAuthToken());
            McpConfigManager.upsertAndroidBridge(this, bridgeServer.getMcpUrl(), bridgeServer.getAuthToken());
        }
    }

    private void applyWakeLockPreference() {
        boolean want = isWakeLockPreferred(this);
        if (want) {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AntigravityMobile::HubWakeLock");
                    wakeLock.setReferenceCounted(false);
                }
            }
            if (wakeLock != null && !wakeLock.isHeld()) {
                wakeLock.acquire();
            }
            wakeLockActive = wakeLock != null && wakeLock.isHeld();
        } else {
            releaseWakeLock();
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (RuntimeException ignored) {
            }
        }
        wakeLockActive = false;
    }

    private String buildStatusSummary() {
        String mode = runningInDebian ? "Debian لينكس" : "الوضع الأساسي";
        String wl = wakeLockActive ? " | WakeLock مفعّل" : " | WakeLock متوقف";
        if (activePort > 0) {
            return mode + " (منفذ " + activePort + ")" + wl;
        }
        return "جاري تشغيل خادم أنتي جرافيتي" + wl;
    }

    private void sendStateRefresh() {
        if (isRunning()) {
            sendReadyBroadcast(activePort, activeUrl, runningInDebian);
        }
    }

    private void stopCurrentProcess() {
        stopping = true;
        running = false;
        activePort = -1;
        activeUrl = null;
        runningInDebian = false;

        Process proc = hubProcess;
        hubProcess = null;
        if (proc != null) {
            proc.destroy();
            try {
                Thread.sleep(150);
            } catch (InterruptedException ignored) {
            }
            if (isProcessAlive(proc)) {
                proc.destroyForcibly();
            }
        }
        if (pollThread != null) pollThread.interrupt();
        if (logThread != null) logThread.interrupt();
    }

    private void startHubProcess() {
        stopping = false;
        running = false;
        activePort = -1;
        activeUrl = null;

        new Thread(() -> {
            ensureBridgeStarted();

            File bin = new File(getApplicationInfo().nativeLibraryDir, "libantigravity.so");
            if (!bin.exists()) {
                sendErrorBroadcast("الملف التنفيذي للخادم غير موجود: " + bin.getAbsolutePath());
                stopSelf();
                return;
            }
            if (!bin.canExecute()) {
                //noinspection ResultOfMethodCallIgnored
                bin.setExecutable(true, false);
            }

            int port = findAvailablePort();
            if (port < 0) {
                sendErrorBroadcast("لا يوجد منفذ متاح بين " + PORT_START + " و " + PORT_END);
                stopSelf();
                return;
            }

            boolean useDebian = LinuxEnv.isInstalled(this) && LinuxEnv.hasProotBinary(this);
            runningInDebian = useDebian;

            try {
                ProcessBuilder pb;
                if (useDebian) {
                    LinuxEnv.ensureRuntimeHelpers(this);
                    java.util.List<String> hubArgs = new java.util.ArrayList<>();
                    hubArgs.add(bin.getAbsolutePath());
                    hubArgs.add("--hub");
                    hubArgs.add("--hub-port=" + port);
                    hubArgs.add("--add-dir");
                    hubArgs.add("/root/workspace");
                    hubArgs.add("--add-dir");
                    hubArgs.add("/sdcard");
                    java.util.List<File> remDirs = LinuxEnv.getRemovableStorageDirs(this);
                    for (int i = 0; i < remDirs.size(); i++) {
                        String shortMount = (i == 0) ? "/ext_sd" : ("/ext_sd" + (i + 1));
                        hubArgs.add("--add-dir");
                        hubArgs.add(shortMount);
                        hubArgs.add("--add-dir");
                        hubArgs.add(remDirs.get(i).getAbsolutePath());
                    }
                    pb = LinuxEnv.buildProotProcess(
                            this,
                            "/root/workspace",
                            hubArgs.toArray(new String[0])
                    );
                    Map<String, String> env = pb.environment();
                    env.put("AGY_ENABLE_HUB", "1");
                    env.put("NODE_OPTIONS", "--dns-result-order=ipv4first");
                } else {
                    File homeDir = getFilesDir();
                    File cacheDir = getCacheDir();
                    File binDir = new File(homeDir, "bin");
                    if (!binDir.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        binDir.mkdirs();
                    }
                    File sdcard = Environment.getExternalStorageDirectory();
                    if (sdcard != null && sdcard.exists()) {
                        pb = new ProcessBuilder(
                                bin.getAbsolutePath(),
                                "--hub",
                                "--hub-port=" + port,
                                "--add-dir",
                                sdcard.getAbsolutePath()
                        );
                    } else {
                        pb = new ProcessBuilder(
                                bin.getAbsolutePath(),
                                "--hub",
                                "--hub-port=" + port
                        );
                    }
                    pb.directory(homeDir);
                    pb.redirectErrorStream(true);
                    Map<String, String> env = pb.environment();
                    env.put("HOME", homeDir.getAbsolutePath());
                    env.put("TMPDIR", cacheDir.getAbsolutePath());
                    env.put("USER", "android");
                    env.put("TZ", TimeZone.getDefault().getID());
                    env.put("AGY_ENABLE_HUB", "1");
                    env.put("NODE_OPTIONS", "--dns-result-order=ipv4first");
                    env.put("PATH", binDir.getAbsolutePath() + ":/system/bin:/vendor/bin");
                }

                File devNull = new File("/dev/null");
                if (devNull.exists()) {
                    pb.redirectInput(ProcessBuilder.Redirect.from(devNull));
                }

                Process proc = pb.start();
                try {
                    proc.getOutputStream().close();
                } catch (IOException ignored) {
                }
                hubProcess = proc;

                startLogReader(proc, port, useDebian);
                startReadinessPoller(proc, port, useDebian);
            } catch (Exception e) {
                sendErrorBroadcast("فشل تشغيل الخادم: " + e.getMessage());
                stopSelf();
            }
        }, "agy-hub-launcher").start();
    }

    private void startLogReader(Process proc, int expectedPort, boolean useDebian) {
        logThread = new Thread(() -> {
            File logFile = new File(getFilesDir(), "hub.log");
            if (logFile.exists() && logFile.length() > MAX_LOG_BYTES) {
                //noinspection ResultOfMethodCallIgnored
                logFile.delete();
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8));
                 FileWriter fw = new FileWriter(logFile, true)) {

                String line;
                while ((line = reader.readLine()) != null) {
                    fw.write(line);
                    fw.write('\n');
                    fw.flush();

                    synchronized (recentLines) {
                        if (recentLines.size() >= 30) {
                            recentLines.removeFirst();
                        }
                        recentLines.addLast(line);
                    }

                    Matcher tokenMatcher = HUB_TOKEN_URL_PATTERN.matcher(line);
                    if (tokenMatcher.find()) {
                        String rawUrl = tokenMatcher.group();
                        String normalizedUrl = rawUrl.replace("http://localhost:", "http://127.0.0.1:");
                        int detectedPort = expectedPort;
                        try {
                            detectedPort = Integer.parseInt(tokenMatcher.group(1));
                        } catch (NumberFormatException ignored) {
                        }
                        activePort = detectedPort;
                        activeUrl = normalizedUrl;
                        running = true;
                        updateNotification(buildStatusSummary());
                        sendReadyBroadcast(detectedPort, normalizedUrl, useDebian);
                    }

                    Matcher authMatcher = GOOGLE_AUTH_PATTERN.matcher(line);
                    if (authMatcher.find()) {
                        String authUrl = authMatcher.group();
                        sendAuthUrlBroadcast(authUrl);
                    }
                }
            } catch (IOException ignored) {
            }
        }, "agy-hub-log");
        logThread.start();
    }

    private void startReadinessPoller(Process proc, int port, boolean useDebian) {
        pollThread = new Thread(() -> {
            String probeUrl = "http://127.0.0.1:" + port + "/";
            int httpOkTicks = 0;

            for (int attempt = 0; attempt < 150 && !stopping; attempt++) {
                if (isRunning()) {
                    return;
                }
                if (!isProcessAlive(proc)) {
                    String tail = getRecentLogTail();
                    sendErrorBroadcast("توقف الخادم قبل البدء" + (tail.isEmpty() ? "" : ": " + tail));
                    stopSelf();
                    return;
                }

                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(probeUrl).openConnection();
                    conn.setConnectTimeout(500);
                    conn.setReadTimeout(500);
                    conn.setRequestMethod("GET");
                    int code = conn.getResponseCode();
                    if (code >= 200 && code < 400) {
                        httpOkTicks++;
                        if (activeUrl != null) {
                            return;
                        }
                        if (httpOkTicks >= 10) {
                            activePort = port;
                            activeUrl = probeUrl;
                            running = true;
                            updateNotification(buildStatusSummary());
                            sendReadyBroadcast(port, probeUrl, useDebian);
                            return;
                        }
                    }
                } catch (IOException ignored) {
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }

                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    return;
                }
            }

            if (!stopping && !isRunning()) {
                String tail = getRecentLogTail();
                sendErrorBroadcast("انتهت مهلة انتظار الخادم على المنفذ " + port
                        + (tail.isEmpty() ? "" : " | " + tail));
                stopSelf();
            }
        }, "agy-hub-poll");
        pollThread.start();
    }

    private int findAvailablePort() {
        for (int port = PORT_START; port <= PORT_END; port++) {
            try (ServerSocket ss = new ServerSocket(port, 1, InetAddress.getByName("127.0.0.1"))) {
                ss.setReuseAddress(true);
                return port;
            } catch (IOException ignored) {
            }
        }
        return -1;
    }

    private String getRecentLogTail() {
        StringBuilder sb = new StringBuilder();
        synchronized (recentLines) {
            for (String line : recentLines) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append(line);
            }
        }
        String res = sb.toString();
        if (res.length() > 300) {
            return res.substring(res.length() - 300);
        }
        return res;
    }

    private static boolean isProcessAlive(Process p) {
        if (p == null) return false;
        try {
            p.exitValue();
            return false;
        } catch (IllegalThreadStateException e) {
            return true;
        }
    }

    private void sendReadyBroadcast(int port, String url, boolean linuxMode) {
        Intent i = new Intent(ACTION_HUB_READY);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_PORT, port);
        i.putExtra(EXTRA_URL, url);
        i.putExtra(EXTRA_LINUX_MODE, linuxMode);
        sendBroadcast(i);
    }

    private void sendErrorBroadcast(String msg) {
        Intent i = new Intent(ACTION_HUB_ERROR);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_MESSAGE, msg);
        sendBroadcast(i);
    }

    private void sendAuthUrlBroadcast(String url) {
        Intent i = new Intent(ACTION_AUTH_URL);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_URL, url);
        sendBroadcast(i);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "خادم أنتي جرافيتي",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("إشعار تشغيل خادم أنتي جرافيتي وجسر أندرويد في الخلفية");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    private void updateNotification(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.notify(NOTIF_ID, buildNotification(text));
        }
    }

    private Notification buildNotification(String text) {
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }

        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, openIntent, piFlags);

        Intent wlIntent = new Intent(this, HubService.class);
        wlIntent.setAction(ACTION_TOGGLE_WAKELOCK);
        PendingIntent wlPi = PendingIntent.getService(this, 2, wlIntent, piFlags);

        Intent stopIntent = new Intent(this, HubService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stopIntent, piFlags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        String wlLabel = wakeLockActive ? "إيقاف WakeLock" : "تشغيل WakeLock";

        return builder
                .setContentTitle("أنتي جرافيتي")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(0, wlLabel, wlPi).build())
                .addAction(new Notification.Action.Builder(0, "إيقاف", stopPi).build())
                .build();
    }

    @Override
    public void onDestroy() {
        stopCurrentProcess();
        if (bridgeServer != null) {
            bridgeServer.stop();
            bridgeServer = null;
        }
        activeBridge = null;
        releaseWakeLock();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
