package com.ahmed.agyhub.mobile;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import com.ahmed.agyhub.mobile.bridge.AndroidBridgeServer;
import com.ahmed.agyhub.mobile.desktop.DesktopServiceLauncher;
import com.ahmed.agyhub.mobile.service.*;
import java.io.*;

public class HubService extends Service {
    public static final String ACTION_HUB_READY = "com.ahmed.agyhub.mobile.ACTION_HUB_READY";
    public static final String ACTION_HUB_ERROR = "com.ahmed.agyhub.mobile.ACTION_HUB_ERROR";
    public static final String ACTION_AUTH_URL = "com.ahmed.agyhub.mobile.ACTION_AUTH_URL";
    public static final String ACTION_STOP = "com.ahmed.agyhub.mobile.ACTION_STOP";
    public static final String ACTION_RESTART = "com.ahmed.agyhub.mobile.ACTION_RESTART";
    public static final String ACTION_TOGGLE_WAKELOCK = "com.ahmed.agyhub.mobile.ACTION_TOGGLE_WAKELOCK";
    public static final String ACTION_SET_WAKELOCK = "com.ahmed.agyhub.mobile.ACTION_SET_WAKELOCK";
    public static final String EXTRA_PORT = "port", EXTRA_MESSAGE = "message", EXTRA_URL = "url", EXTRA_LINUX_MODE = "linux_mode", EXTRA_ENABLED = "enabled";

    public static volatile boolean running = false, runningInDebian = false, wakeLockActive = false;
    public static volatile int activePort = -1;
    public static volatile String activeUrl = null;
    public static volatile AndroidBridgeServer activeBridge = null;
    private volatile boolean stopping = false;
    private volatile Process hubProcess;
    private Thread logThread, pollThread;
    private final HubWakeLockHelper wakeLockHelper = new HubWakeLockHelper();
    private AndroidBridgeServer bridgeServer;
    public static boolean isRunning() { return running && activePort > 0 && activeUrl != null; }
    public static boolean isWakeLockPreferred(Context c) { return HubWakeLockHelper.isPreferred(c); }
    public static void setWakeLockPreferred(Context c, boolean on) { HubWakeLockHelper.setPreferred(c, on); }

    @Override public void onCreate() { super.onCreate(); HubNotificationHelper.createChannel(this); ensureBridgeStarted(); wakeLockHelper.applyPreference(this); }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) { stopSelf(); return START_NOT_STICKY; }
        if (ACTION_TOGGLE_WAKELOCK.equals(action) || ACTION_SET_WAKELOCK.equals(action)) {
            setWakeLockPreferred(this, ACTION_TOGGLE_WAKELOCK.equals(action) ? !isWakeLockPreferred(this) : intent.getBooleanExtra(EXTRA_ENABLED, true));
            wakeLockHelper.applyPreference(this); HubNotificationHelper.updateNotification(this, HubNotificationHelper.buildStatusSummary());
            if (isRunning()) HubBroadcasts.sendReady(this, activePort, activeUrl, runningInDebian);
            return START_STICKY;
        }
        ensureBridgeStarted(); wakeLockHelper.applyPreference(this);
        Notification n = HubNotificationHelper.buildNotification(this, HubNotificationHelper.buildStatusSummary());
        if (Build.VERSION.SDK_INT >= 29) startForeground(HubNotificationHelper.NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(HubNotificationHelper.NOTIF_ID, n);
        if (ACTION_RESTART.equals(action)) { stopCurrentProcess(); startHubProcess(); return START_STICKY; }
        if (!HubProcessFactory.isAlive(hubProcess)) startHubProcess();
        else if (isRunning()) HubBroadcasts.sendReady(this, activePort, activeUrl, runningInDebian);
        return START_STICKY;
    }

    private void ensureBridgeStarted() {
        if (bridgeServer == null) bridgeServer = new AndroidBridgeServer(this);
        if (bridgeServer.getPort() > 0 || bridgeServer.start()) {
            activeBridge = bridgeServer;
            LinuxEnv.writeBridgeEnvFile(this, bridgeServer.getPort(), bridgeServer.getAuthToken());
            McpConfigManager.upsertAndroidBridge(this, bridgeServer.getMcpUrl(), bridgeServer.getAuthToken());
        }
    }

    private void stopCurrentProcess() {
        stopping = true; running = false; activePort = -1; activeUrl = null; runningInDebian = false;
        Process proc = hubProcess; hubProcess = null; HubProcessFactory.destroyQuietly(proc);
        if (pollThread != null) pollThread.interrupt(); if (logThread != null) logThread.interrupt();
    }

    private void startHubProcess() {
        stopping = false; running = false; activePort = -1; activeUrl = null;
        new Thread(() -> {
            ensureBridgeStarted();
            File bin = new File(getApplicationInfo().nativeLibraryDir, "libantigravity.so");
            if (!bin.exists()) { HubBroadcasts.sendError(this, "الملف التنفيذي للخادم غير موجود"); stopSelf(); return; }
            if (!bin.canExecute()) bin.setExecutable(true, false);
            int port = HubProcessFactory.findAvailablePort();
            if (port < 0) { HubBroadcasts.sendError(this, "لا يوجد منفذ متاح"); stopSelf(); return; }
            boolean useDebian = LinuxEnv.isInstalled(this) && LinuxEnv.hasProotBinary(this); runningInDebian = useDebian;
            try {
                if (DesktopServiceLauncher.shouldLaunchDesktop(this, useDebian)) {
                    DesktopServiceLauncher.Started s = DesktopServiceLauncher.start(this, port, () -> stopping);
                    hubProcess = s.proc; logThread = s.logThread; pollThread = s.pollThread; return;
                }
                Process proc = HubProcessFactory.createBuilder(this, bin, port, useDebian).start();
                try { proc.getOutputStream().close(); } catch (IOException ignored) {}
                hubProcess = proc; HubOutputMonitor monitor = new HubOutputMonitor();
                logThread = monitor.start(this, proc, port, useDebian);
                pollThread = HubReadinessPoller.start(this, proc, port, useDebian, monitor, () -> stopping);
            } catch (Exception e) { HubBroadcasts.sendError(this, "فشل تشغيل الخادم: " + e.getMessage()); stopSelf(); }
        }, "agy-hub-launcher").start();
    }

    @Override public void onDestroy() {
        stopCurrentProcess(); if (bridgeServer != null) { bridgeServer.stop(); bridgeServer = null; }
        activeBridge = null; wakeLockHelper.release(); super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}