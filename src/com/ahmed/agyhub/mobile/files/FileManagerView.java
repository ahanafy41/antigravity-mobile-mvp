package com.ahmed.agyhub.mobile.files;

import android.app.Activity;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.ui.UiTheme;

/**
 * Accessible RTL view hierarchy for the built-in File Manager tab.
 */
public final class FileManagerView {

    public final LinearLayout root;
    public final TextView pathHeader;
    public final Button rootsBtn, upBtn, newBtn, refreshBtn;
    public final Button hiddenBtn, searchBtn, pasteBtn, copyPathBtn;
    public final Button grantPermBtn;
    public final TextView emptyView;
    public final ListView listView;

    public FileManagerView(Activity a, FileListAdapter adapter) {
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiTheme.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        pathHeader = new TextView(a);
        pathHeader.setTextColor(UiTheme.ACCENT);
        pathHeader.setBackgroundColor(UiTheme.SURFACE);
        pathHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        int p = UiTheme.dp(a, 10);
        pathHeader.setPadding(p, UiTheme.dp(a, 8), p, UiTheme.dp(a, 8));
        pathHeader.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(pathHeader);

        LinearLayout row1 = makeRow(a);
        rootsBtn = UiTheme.makeEqualActionButton(a, "الأماكن", "اختيار جذر التخزين أو البيئة أو كارت الميموري", UiTheme.PRIMARY);
        upBtn = UiTheme.makeEqualActionButton(a, "أعلى", "الرجوع للمجلد الأعلى", UiTheme.BTN);
        newBtn = UiTheme.makeEqualActionButton(a, "جديد", "إنشاء مجلد أو ملف جديد", UiTheme.SUCCESS);
        refreshBtn = UiTheme.makeEqualActionButton(a, "تحديث", "تحديث قائمة الملفات", UiTheme.BTN);
        row1.addView(rootsBtn); row1.addView(upBtn); row1.addView(newBtn); row1.addView(refreshBtn);
        root.addView(row1);

        LinearLayout row2 = makeRow(a);
        hiddenBtn = UiTheme.makeEqualActionButton(a, "المخفي: لا", "تبديل إظهار الملفات المخفية", UiTheme.BTN);
        searchBtn = UiTheme.makeEqualActionButton(a, "بحث", "تصفية الملفات بالاسم", UiTheme.BTN);
        pasteBtn = UiTheme.makeEqualActionButton(a, "لصق", "لصق الملف أو المجلد المنسوخ هنا", UiTheme.PRIMARY);
        pasteBtn.setVisibility(View.GONE);
        copyPathBtn = UiTheme.makeEqualActionButton(a, "نسخ المسار", "نسخ مسار لينكس للمجلد الحالي", UiTheme.BTN);
        row2.addView(hiddenBtn); row2.addView(searchBtn); row2.addView(pasteBtn); row2.addView(copyPathBtn);
        root.addView(row2);

        grantPermBtn = UiTheme.makeFullWidthButton(a, "منح إذن الوصول لكل الملفات لقراءة الجهاز والكارت", UiTheme.DANGER);
        grantPermBtn.setVisibility(View.GONE);
        root.addView(grantPermBtn);

        emptyView = new TextView(a);
        emptyView.setTextColor(UiTheme.MUTED);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(p, UiTheme.dp(a, 24), p, UiTheme.dp(a, 24));
        emptyView.setVisibility(View.GONE);
        root.addView(emptyView);

        listView = new ListView(a);
        listView.setAdapter(adapter);
        listView.setBackgroundColor(UiTheme.BG);
        listView.setDividerHeight(UiTheme.dp(a, 1));
        listView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(listView);
    }

    private static LinearLayout makeRow(Activity a) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundColor(UiTheme.PANEL_BG);
        int h = UiTheme.dp(a, 4), v = UiTheme.dp(a, 3);
        row.setPadding(h, v, h, v);
        return row;
    }
}
