package com.ahmed.agyhub.mobile.bridge;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AndroidBridgeServer {

    public static final String PREFS_NAME = BridgePrefs.PREFS_NAME;
    public static final String PREF_BATTERY = BridgePrefs.PREF_BATTERY;
    public static final String PREF_NETWORK = BridgePrefs.PREF_NETWORK;
    public static final String PREF_CLIPBOARD = BridgePrefs.PREF_CLIPBOARD;
    public static final String PREF_NOTIFY = BridgePrefs.PREF_NOTIFY;
    public static final String PREF_INTENTS = BridgePrefs.PREF_INTENTS;
    public static final String PREF_HARDWARE = BridgePrefs.PREF_HARDWARE;
    public static final String PREF_WIFI = BridgePrefs.PREF_WIFI;
    public static final String PREF_DIALOG = BridgePrefs.PREF_DIALOG;
    public static final String PREF_APPS = BridgePrefs.PREF_APPS;

    private static final int PORT_START = 4435;
    private static final int PORT_END = 4450;

    private final String authToken = BridgeHttpCodec.generateToken();
    private final BridgeToolDispatcher dispatcher;
    private volatile boolean running = false;
    private volatile int port = -1;
    private ServerSocket serverSocket;
    private ExecutorService pool;

    public AndroidBridgeServer(Context ctx) {
        this.dispatcher = new BridgeToolDispatcher(ctx);
    }

    public static boolean isCapabilityEnabled(Context ctx, String key) { return BridgePrefs.isEnabled(ctx, key); }
    public static void setCapabilityEnabled(Context ctx, String key, boolean on) { BridgePrefs.setEnabled(ctx, key, on); }
    public int getPort() { return port; }
    public String getAuthToken() { return authToken; }
    public String getMcpUrl() { return "http://127.0.0.1:" + port + "/mcp"; }
    public JSONObject invokeTool(String name, JSONObject args) throws JSONException { return dispatcher.invoke(name, args); }

    public boolean start() {
        if (running) return true;
        try {
            InetAddress loopback = InetAddress.getByName("127.0.0.1");
            for (int p = PORT_START; p <= PORT_END; p++) {
                try { serverSocket = new ServerSocket(p, 16, loopback); port = p; break; } catch (IOException ignored) {}
            }
        } catch (IOException e) { return false; }
        if (serverSocket == null) return false;
        running = true;
        pool = Executors.newCachedThreadPool();
        Thread t = new Thread(() -> {
            while (running) {
                try {
                    Socket s = serverSocket.accept();
                    pool.execute(() -> BridgeClientHandler.handle(s, port, authToken, dispatcher));
                } catch (IOException e) { if (!running) break; }
            }
        }, "agy-bridge-accept");
        t.setDaemon(true);
        t.start();
        return true;
    }

    public void stop() {
        running = false;
        dispatcher.shutdown();
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        serverSocket = null;
        if (pool != null) { pool.shutdownNow(); pool = null; }
        port = -1;
    }
}
