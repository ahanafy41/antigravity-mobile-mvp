package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.util.List;

public final class TerminalLineAdapter extends ArrayAdapter<String> {

    private final Activity activity;

    public TerminalLineAdapter(Activity activity, List<String> lines) {
        super(activity, android.R.layout.simple_list_item_1, lines);
        this.activity = activity;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        TextView tv;
        if (convertView instanceof TextView) {
            tv = (TextView) convertView;
        } else {
            tv = new TextView(activity);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tv.setPadding(UiTheme.dp(activity, 10), UiTheme.dp(activity, 8),
                    UiTheme.dp(activity, 10), UiTheme.dp(activity, 8));
            tv.setMinHeight(UiTheme.dp(activity, 40));
            tv.setGravity(Gravity.CENTER_VERTICAL);
            tv.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
        }
        String line = getItem(position);
        if (line == null) line = "";
        tv.setText(line);
        if (line.startsWith("root@debian:") || line.startsWith("$ ")) tv.setTextColor(UiTheme.ACCENT);
        else if (line.startsWith("[خطأ")) tv.setTextColor(Color.parseColor("#FCA5A5"));
        else tv.setTextColor(Color.parseColor("#E2E8F0"));
        return tv;
    }
}
