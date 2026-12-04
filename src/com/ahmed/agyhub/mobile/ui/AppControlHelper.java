package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;

import com.ahmed.agyhub.mobile.HubService;

public final class AppControlHelper {

    private AppControlHelper() {
    }

    public static void startHubService(Activity a, boolean restart) {
        Intent i = new Intent(a, HubService.class);
        if (restart) i.setAction(HubService.ACTION_RESTART);
        if (Build.VERSION.SDK_INT >= 26) a.startForegroundService(i);
        else a.startService(i);
    }

    public static void relaunch(Activity a, TerminalController term) {
        term.stopActiveCommand();
        a.stopService(new Intent(a, HubService.class));
        Intent l = a.getPackageManager().getLaunchIntentForPackage(a.getPackageName());
        if (l != null) {
            l.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            a.startActivity(l);
        }
        a.finish();
        Runtime.getRuntime().exit(0);
    }

    public static void stopAndExit(Activity a, TerminalController term) {
        term.stopActiveCommand();
        a.stopService(new Intent(a, HubService.class));
        a.finish();
    }
}
