package com.ahmed.agyhub.mobile.files;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.core.FileManagerPolicy;
import com.ahmed.agyhub.mobile.ui.UiTheme;

import java.util.List;

/**
 * Swipeable line-by-line ListView adapter for accessible text/code viewing & editing.
 */
public final class LineTextEditorAdapter extends BaseAdapter {

    private final Context ctx;
    private final List<String> lines;

    public LineTextEditorAdapter(Context ctx, List<String> lines) {
        this.ctx = ctx;
        this.lines = lines;
    }

    @Override public int getCount() { return lines.size(); }
    @Override public String getItem(int position) { return lines.get(position); }
    @Override public long getItemId(int position) { return position; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        TextView tv = convertView instanceof TextView ? (TextView) convertView : createRow();
        String line = lines.get(position);
        String label = FileManagerPolicy.formatLineLabel(position + 1, line);
        tv.setText(label);
        tv.setContentDescription(label);
        tv.setTextColor(line == null || line.isEmpty() ? UiTheme.MUTED : UiTheme.TEXT);
        return tv;
    }

    private TextView createRow() {
        TextView tv = new TextView(ctx);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setMinHeight(UiTheme.dp(ctx, 48));
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        int h = UiTheme.dp(ctx, 10), v = UiTheme.dp(ctx, 8);
        tv.setPadding(h, v, h, v);
        tv.setBackgroundColor(UiTheme.CONSOLE_BG);
        return tv;
    }
}
