package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;

public final class SettingsDialogs {

    public interface StatusCallback { void onStatus(String message); }
    public interface OutputCallback { void onOutput(String text); }

    private SettingsDialogs() {}

    public static void showFirstRunWelcomeDialog(Activity a, Runnable onStart, Runnable onSkip) {
        WelcomeDialog.show(a, onStart, onSkip);
    }

    public static void showAddRemoteMcpDialog(Activity a, StatusCallback cb, Runnable onRestart) {
        RemoteMcpDialogs.showAdd(a, cb, onRestart);
    }

    public static void showManageMcpDialog(Activity a, StatusCallback cb) {
        RemoteMcpDialogs.showManage(a, cb);
    }

    public static void showAddVpsDialog(Activity a, StatusCallback sCb, OutputCallback oCb) {
        VpsDialog.showAdd(a, sCb, oCb);
    }
}
