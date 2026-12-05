package com.ahmed.agyhub.mobile.browser;

import android.app.Activity;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.ahmed.agyhub.mobile.ui.UiTheme;

/** Accessible RTL top toolbar (navigation, desktop toggle, and URL bar) for the built-in browser. */
final class InAppBrowserToolbar {

    final LinearLayout view;
    final EditText urlInput;
    final Button desktopBtn;

    InAppBrowserToolbar(Activity a, Runnable onBack, Runnable onForward,
                        Runnable onReload, Runnable onToggleDesktop, Runnable onGo) {
        view = new LinearLayout(a);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setBackgroundColor(UiTheme.SURFACE);
        view.setGravity(Gravity.CENTER_VERTICAL);
        int pad = UiTheme.dp(a, 4);
        view.setPadding(pad, pad, pad, pad);

        view.addView(makeNavBtn(a, "رجوع", "الرجوع للصفحة السابقة", onBack));
        view.addView(makeNavBtn(a, "تقدم", "الانتقال للصفحة التالية", onForward));
        view.addView(makeNavBtn(a, "تحديث", "إعادة تحميل الصفحة", onReload));
        desktopBtn = makeNavBtn(a, "موبايل", "وضع الموبايل. اضغط للتبديل إلى وضع سطح المكتب", onToggleDesktop);
        view.addView(desktopBtn);

        urlInput = new EditText(a);
        urlInput.setHint("اكتب رابط موقع مثل example.com");
        urlInput.setHintTextColor(UiTheme.MUTED);
        urlInput.setTextColor(UiTheme.TEXT);
        urlInput.setBackgroundColor(UiTheme.BG);
        urlInput.setSingleLine(true);
        urlInput.setTextDirection(View.TEXT_DIRECTION_LTR);
        urlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlInput.setMinHeight(UiTheme.dp(a, 48));
        urlInput.setPadding(UiTheme.dp(a, 8), UiTheme.dp(a, 6), UiTheme.dp(a, 8), UiTheme.dp(a, 6));
        urlInput.setContentDescription("شريط عنوان المتصفح الداخلي");
        urlInput.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_GO || id == EditorInfo.IME_ACTION_DONE) {
                onGo.run(); return true;
            }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(UiTheme.dp(a, 3), 0, UiTheme.dp(a, 3), 0);
        urlInput.setLayoutParams(lp);
        view.addView(urlInput);
        view.addView(makeNavBtn(a, "انتقال", "فتح الرابط في المتصفح الداخلي", onGo));
    }

    void setDesktopActive(boolean desktop) {
        desktopBtn.setText(desktop ? "ديسكتوب" : "موبايل");
        desktopBtn.setBackgroundColor(desktop ? UiTheme.PRIMARY : UiTheme.BTN);
        desktopBtn.setSelected(desktop);
        desktopBtn.setContentDescription(desktop
                ? "وضع سطح المكتب مفعّل. اضغط للتبديل إلى وضع الموبايل"
                : "وضع الموبايل مفعّل. اضغط للتبديل إلى وضع سطح المكتب");
    }

    private static Button makeNavBtn(Activity a, String label, String desc, Runnable action) {
        Button b = new Button(a);
        b.setText(label); b.setContentDescription(desc); b.setAllCaps(false);
        b.setTextColor(UiTheme.TEXT); b.setBackgroundColor(UiTheme.BTN);
        b.setMinHeight(UiTheme.dp(a, 48)); b.setMinWidth(UiTheme.dp(a, 48));
        b.setPadding(UiTheme.dp(a, 6), UiTheme.dp(a, 4), UiTheme.dp(a, 6), UiTheme.dp(a, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UiTheme.dp(a, 48));
        lp.setMargins(UiTheme.dp(a, 2), 0, UiTheme.dp(a, 2), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        return b;
    }
}
