package com.ahmed.agyhub.mobile.service;

import android.content.Context;

import com.ahmed.agyhub.mobile.HubService;
import com.ahmed.agyhub.mobile.core.DesktopReleaseParser;
import com.ahmed.agyhub.mobile.core.HubOutputParser;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;

public final class HubOutputMonitor {

    private static final long MAX_LOG_BYTES = 512 * 1024;
    private final Deque<String> recentLines = new ArrayDeque<>(40);
    private volatile DesktopReleaseParser.PortMatch detectedDesktopPort;

    public DesktopReleaseParser.PortMatch getDetectedDesktopPort() { return detectedDesktopPort; }

    public Thread start(Context ctx, Process proc, int expectedPort, boolean useDebian) {
        Thread t = new Thread(() -> runLoop(ctx, proc, expectedPort, useDebian), "agy-hub-log");
        t.start();
        return t;
    }

    private void runLoop(Context ctx, Process proc, int expectedPort, boolean useDebian) {
        File logFile = new File(ctx.getFilesDir(), "hub.log");
        if (logFile.exists() && logFile.length() > MAX_LOG_BYTES) logFile.delete();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8));
             FileWriter fw = new FileWriter(logFile, true)) {
            String line;
            while ((line = reader.readLine()) != null) {
                fw.write(line);
                fw.write('\n');
                fw.flush();
                appendRecent(line);
                handleLine(ctx, line, expectedPort, useDebian);
            }
        } catch (IOException ignored) {
        }
    }

    private void appendRecent(String line) {
        synchronized (recentLines) {
            if (recentLines.size() >= 30) recentLines.removeFirst();
            recentLines.addLast(line);
        }
    }

    private void handleLine(Context ctx, String line, int expectedPort, boolean useDebian) {
        HubOutputParser.HubUrlMatch urlMatch = HubOutputParser.parseHubTokenUrl(line);
        if (urlMatch != null) {
            int port = urlMatch.port > 0 ? urlMatch.port : expectedPort;
            HubService.activePort = port;
            HubService.activeUrl = urlMatch.normalizedUrl;
            HubService.running = true;
            HubNotificationHelper.updateNotification(ctx, HubNotificationHelper.buildStatusSummary());
            HubBroadcasts.sendReady(ctx, port, urlMatch.normalizedUrl, useDebian);
        }
        DesktopReleaseParser.PortMatch pm = DesktopReleaseParser.parseListenPort(line);
        if (pm != null) detectedDesktopPort = pm;
        String authUrl = HubOutputParser.parseGoogleAuthUrl(line);
        if (authUrl == null) authUrl = DesktopReleaseParser.parseOpenUrlLine(line);
        if (authUrl != null) HubBroadcasts.sendAuthUrl(ctx, authUrl);
    }

    public String getTail() {
        StringBuilder sb = new StringBuilder();
        synchronized (recentLines) {
            for (String line : recentLines) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append(line);
            }
        }
        String res = sb.toString();
        return res.length() > 300 ? res.substring(res.length() - 300) : res;
    }
}
