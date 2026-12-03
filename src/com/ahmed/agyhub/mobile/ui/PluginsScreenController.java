package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.core.PluginCatalogParser;
import com.ahmed.agyhub.mobile.plugins.PluginStoreManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Independent UI sub-screen controller for the 17-plugin ARM64 Android Marketplace.
 */
public final class PluginsScreenController {

    public interface Host {
        void onLiveStatus(String message);
        void onBackToSettingsMenu();
        void onRestartHubRequested();
    }

    private final Activity activity;
    private final Host host;
    private final View rootView;
    private final LinearLayout listColumn;
    private final TextView statusBox;
    private final List<PluginCatalogParser.PluginEntry> catalog;

    public PluginsScreenController(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        this.catalog = PluginStoreManager.loadCatalog(activity);

        ScrollView scroll = UiTheme.makeSubScroll(activity);
        LinearLayout col = UiTheme.makeSubColumn(activity);

        Button backBtn = UiTheme.makeFullWidthButton(activity, "رجوع إلى قائمة الإعدادات", UiTheme.SURFACE);
        backBtn.setOnClickListener(v -> host.onBackToSettingsMenu());
        col.addView(backBtn);

        col.addView(UiTheme.makeSectionHeading(activity, "متجر إضافات أندرويد (17 إضافة ARM64)"));

        TextView credit = new TextView(activity);
        credit.setText("إضافات ARM64 مجانية غير تجارية من Yhoanes/antigravity-android-plugins. اضغط على أي إضافة لتثبيتها أو إزالتها.");
        credit.setTextColor(UiTheme.MUTED);
        credit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        credit.setPadding(UiTheme.dp(activity, 4), UiTheme.dp(activity, 4),
                UiTheme.dp(activity, 4), UiTheme.dp(activity, 8));
        col.addView(credit);

        statusBox = UiTheme.makeOutputBox(activity, "اختر إضافة من القائمة لعرض تفاصيلها وتثبيتها.");
        col.addView(statusBox);

        listColumn = new LinearLayout(activity);
        listColumn.setOrientation(LinearLayout.VERTICAL);
        col.addView(listColumn);

        scroll.addView(col);
        this.rootView = scroll;
        refreshList();
    }

    public View getView() {
        return rootView;
    }

    public void refreshList() {
        activity.runOnUiThread(() -> {
            listColumn.removeAllViews();
            for (PluginCatalogParser.PluginEntry entry : catalog) {
                boolean installed = PluginStoreManager.isInstalled(activity, entry.id);
                String sizeLabel = formatSize(entry.sizeBytes);
                String btnTitle = (installed ? "[مثبت] " : "[متاح] ")
                        + entry.displayName + " (" + sizeLabel + ")";
                Button btn = UiTheme.makeFullWidthButton(activity, btnTitle,
                        installed ? UiTheme.SUCCESS : UiTheme.BTN);
                btn.setOnClickListener(v -> showPluginDialog(entry, installed));
                listColumn.addView(btn);
            }
        });
    }

    private void showPluginDialog(PluginCatalogParser.PluginEntry entry, boolean installed) {
        String msg = "الإصدار: " + entry.version + "\n"
                + "الحجم: " + formatSize(entry.sizeBytes) + "\n\n"
                + entry.description + "\n\n"
                + (installed ? "الإضافة مثبتة ومفعّلة حالياً." : "اضغط تثبيت لتحميل الإضافة وتفعيلها فوراً.");

        AlertDialog.Builder b = new AlertDialog.Builder(activity)
                .setTitle(entry.displayName)
                .setMessage(msg);

        if (installed) {
            b.setPositiveButton("إزالة الإضافة", (d, w) -> {
                PluginStoreManager.uninstallPlugin(activity, entry.id);
                String done = "تمت إزالة " + entry.displayName + ". أعد تشغيل الخادم لتطبيق التغيير.";
                statusBox.setText(done);
                host.onLiveStatus(done);
                refreshList();
            });
        } else {
            b.setPositiveButton("تثبيت وتفعيل الآن", (d, w) -> installAsync(entry));
        }
        b.setNegativeButton("إغلاق", null).show();
    }

    private void installAsync(PluginCatalogParser.PluginEntry entry) {
        host.onLiveStatus("بدأ تثبيت " + entry.displayName + "...");
        statusBox.setText("جاري التحميل...");
        new Thread(() -> {
            try {
                PluginStoreManager.installPlugin(activity, entry, msg -> {
                    host.onLiveStatus(msg);
                    activity.runOnUiThread(() -> statusBox.setText(msg));
                });
                refreshList();
                activity.runOnUiThread(() -> new AlertDialog.Builder(activity)
                        .setTitle("تم التثبيت بنجاح")
                        .setMessage("تم تثبيت وتفعيل " + entry.displayName + ".\nهل تريد إعادة تشغيل خادم Antigravity الآن لتظهر أدواتها فوراً؟")
                        .setPositiveButton("إعادة تشغيل الخادم الآن", (d, w) -> host.onRestartHubRequested())
                        .setNegativeButton("لاحقاً", null)
                        .show());
            } catch (Exception e) {
                String err = "فشل تثبيت " + entry.displayName + ": " + e.getMessage();
                host.onLiveStatus(err);
                activity.runOnUiThread(() -> statusBox.setText(err));
            }
        }, "agy-plugin-install").start();
    }

    private static String formatSize(long bytes) {
        if (bytes >= 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return Math.max(1L, bytes / 1024L) + " KB";
    }
}
