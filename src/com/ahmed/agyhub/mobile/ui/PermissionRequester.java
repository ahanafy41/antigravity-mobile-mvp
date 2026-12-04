package com.ahmed.agyhub.mobile.ui;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

public final class PermissionRequester {

    public static final int REQ_STARTUP_PERMS = 1001;
    public static final int REQ_MIC_FOR_WEB = 1002;
    public static final int REQ_STORAGE_LEGACY = 1003;
    public static final int REQ_LOCATION_PERM = 1004;
    public static final int REQ_CAMERA_PERM = 1005;

    private PermissionRequester() {
    }

    public static void requestStartup(Activity a) {
        List<String> needed = new ArrayList<>();
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33
                && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) a.requestPermissions(needed.toArray(new String[0]), REQ_STARTUP_PERMS);
    }

    public static void requestMic(Activity a, SettingsController settings) {
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            settings.setLiveStatus("صلاحية الميكروفون ممنوحة بالفعل.");
            return;
        }
        a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_STARTUP_PERMS);
    }

    public static void requestLocation(Activity a, SettingsController settings) {
        if (a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            settings.setLiveStatus("صلاحية الموقع الجغرافي (GPS) ممنوحة بالفعل.");
            return;
        }
        a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION_PERM);
    }

    public static void requestCamera(Activity a, SettingsController settings) {
        if (a.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            settings.setLiveStatus("صلاحية الكاميرا ممنوحة بالفعل.");
            return;
        }
        a.requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERM);
    }

    public static boolean hasAllFiles(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestAllFiles(Activity a, SettingsController settings) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.getPackageName())));
            } catch (ActivityNotFoundException e) {
                try { a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
                catch (ActivityNotFoundException ignored) { settings.setLiveStatus("تعذر فتح إعدادات صلاحية الملفات."); }
            }
        } else {
            a.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE_LEGACY);
        }
    }
}
