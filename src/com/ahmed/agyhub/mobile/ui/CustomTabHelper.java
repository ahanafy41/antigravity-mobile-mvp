package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

public final class CustomTabHelper {

    private CustomTabHelper() {
    }

    public static void open(Activity activity, String url, SettingsDialogs.StatusCallback statusCb) {
        activity.runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            Bundle ex = new Bundle();
            ex.putBinder("android.support.customtabs.extra.SESSION", null);
            ex.putInt("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF0F172A);
            i.putExtras(ex);
            i.setPackage("com.android.chrome");
            try {
                activity.startActivity(i);
            } catch (ActivityNotFoundException e) {
                i.setPackage(null);
                try {
                    activity.startActivity(i);
                } catch (ActivityNotFoundException ignored) {
                    statusCb.onStatus("لا يوجد متصفح متاح لفتح رابط تسجيل الدخول");
                    return;
                }
            }
            statusCb.onStatus("تم فتح تسجيل الدخول في كروم");
        });
    }
}
