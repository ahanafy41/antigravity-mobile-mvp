package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.core.PluginCatalogParser;
import com.ahmed.agyhub.mobile.plugins.PluginStoreManager;

import java.util.List;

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
        credit.setPadding(UiTheme.dp(activity, 4), UiTheme.dp(activity, 4), UiTheme.dp(activity, 4), UiTheme.dp(activity, 8));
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

    public View getView() { return rootView; }

    public void refreshList() {
        activity.runOnUiThread(() -> {
            listColumn.removeAllViews();
            for (PluginCatalogParser.PluginEntry entry : catalog) {
                boolean installed = PluginStoreManager.isInstalled(activity, entry.id);
                String btnTitle = (installed ? "[مثبت] " : "[متاح] ")
                        + entry.displayName + " (" + PluginDialogHelper.formatSize(entry.sizeBytes) + ")";
                Button btn = UiTheme.makeFullWidthButton(activity, btnTitle, installed ? UiTheme.SUCCESS : UiTheme.BTN);
                btn.setOnClickListener(v -> PluginDialogHelper.showDialog(
                        activity, entry, installed, statusBox, host, this::refreshList));
                listColumn.addView(btn);
            }
        });
    }
}
