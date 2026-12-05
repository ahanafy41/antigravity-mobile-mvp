package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import com.ahmed.agyhub.mobile.core.BrowserTabPolicy;
import com.ahmed.agyhub.mobile.ui.UiTheme;
import java.util.List;

/** Accessible RTL multi-tab strip (48dp touch targets, TalkBack/Jieshuo friendly). */
final class BrowserTabBarView {

    interface Listener {
        void onNewTab();
        void onSelectTab(String tabId);
        void onCloseTab(String tabId);
    }

    final HorizontalScrollView view;
    private final Activity activity;
    private final LinearLayout row;
    private final Listener listener;
    private String lastSignature = "";

    BrowserTabBarView(Activity a, Listener listener) {
        this.activity = a;
        this.listener = listener;
        view = new HorizontalScrollView(a);
        view.setHorizontalScrollBarEnabled(false);
        view.setBackgroundColor(UiTheme.BG);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = UiTheme.dp(a, 4);
        row.setPadding(p, p, p, p);
        view.addView(row);
    }

    void render(List<BrowserTabSession> tabs, String activeId) {
        String sig = buildSignature(tabs, activeId);
        if (sig.equals(lastSignature)) return;
        lastSignature = sig;
        row.removeAllViews();
        row.addView(makeBtn("+ تبويب", "فتح تبويب جديد في المتصفح الداخلي", UiTheme.BTN, false, listener::onNewTab));
        boolean allowClose = tabs.size() > 1;
        for (int i = 0; i < tabs.size(); i++) {
            BrowserTabSession t = tabs.get(i);
            boolean active = t.id.equals(activeId);
            String label = BrowserTabPolicy.formatTabLabel(i + 1, t.title, t.url, t.desktopMode);
            String desc = "تبويب " + (i + 1) + ": " + label
                    + (t.desktopMode ? "، وضع سطح المكتب" : "")
                    + (BrowserTabPolicy.isAgentOwned(t.owner) ? "، تبويب الوكيل" : "")
                    + (active ? "، نشط حالياً" : "");
            int bg = active ? UiTheme.PRIMARY : UiTheme.SURFACE;
            row.addView(makeBtn(label, desc, bg, active, () -> listener.onSelectTab(t.id)));
            if (allowClose) {
                row.addView(makeBtn("×", "إغلاق " + label, UiTheme.BTN, false, () -> listener.onCloseTab(t.id)));
            }
        }
    }

    private Button makeBtn(String text, String desc, int bg, boolean selected, Runnable onClick) {
        Button b = new Button(activity);
        b.setText(text); b.setContentDescription(desc); b.setAllCaps(false);
        b.setTextColor(UiTheme.TEXT); b.setBackgroundColor(bg); b.setSelected(selected);
        b.setMinHeight(UiTheme.dp(activity, 48)); b.setMinWidth(UiTheme.dp(activity, 48));
        b.setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 4), UiTheme.dp(activity, 10), UiTheme.dp(activity, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UiTheme.dp(activity, 48));
        lp.setMargins(UiTheme.dp(activity, 2), 0, UiTheme.dp(activity, 2), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private static String buildSignature(List<BrowserTabSession> tabs, String activeId) {
        StringBuilder sb = new StringBuilder(activeId).append('|').append(tabs.size());
        for (int i = 0; i < tabs.size(); i++) {
            BrowserTabSession t = tabs.get(i);
            sb.append('|').append(t.id).append(':').append(t.desktopMode).append(':')
                    .append(t.owner).append(':').append(BrowserTabPolicy.formatTabLabel(i + 1, t.title, t.url, t.desktopMode));
        }
        return sb.toString();
    }
}
