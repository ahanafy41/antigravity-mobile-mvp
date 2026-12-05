package com.ahmed.agyhub.mobile.browser;

import android.content.Context;
import android.content.SharedPreferences;

/** User preference controlling whether agent browser tabs open silently or auto-display. */
public final class BrowserPrefs {

    private static final String PREFS_NAME = "agy_browser_prefs";
    private static final String PREF_AUTO_SHOW_AGENT = "auto_show_agent_tab";

    private BrowserPrefs() {}

    public static boolean isAutoShowAgentTab(Context ctx) {
        return prefs(ctx).getBoolean(PREF_AUTO_SHOW_AGENT, false);
    }

    public static void setAutoShowAgentTab(Context ctx, boolean show) {
        prefs(ctx).edit().putBoolean(PREF_AUTO_SHOW_AGENT, show).apply();
    }

    public static boolean toggleAutoShowAgentTab(Context ctx) {
        boolean next = !isAutoShowAgentTab(ctx);
        setAutoShowAgentTab(ctx, next);
        return next;
    }

    public static String statusLabel(Context ctx) {
        return "تبويب الوكيل في المتصفح: " + (isAutoShowAgentTab(ctx) ? "عرض تلقائي مباشر" : "صامت في الخلفية");
    }

    public static String toggleMessage(boolean autoShow) {
        return autoShow
                ? "تم تفعيل العرض التلقائي: ستظهر تبويبة الوكيل أمامك عند التصفح."
                : "تم تفعيل الوضع الصامت: سيعمل الوكيل في الخلفية بدون تغيير شاشتك.";
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
