package com.ahmed.agyhub.mobile.files;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.core.FileManagerPolicy;
import com.ahmed.agyhub.mobile.ui.UiTheme;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Accessible line-by-line ListView adapter for files and folders (TalkBack / Jieshuo ready).
 */
public final class FileListAdapter extends BaseAdapter {

    private final Context ctx;
    private final List<File> items = new ArrayList<>();

    public FileListAdapter(Context ctx) {
        this.ctx = ctx;
    }

    public void setItems(List<File> next) {
        items.clear();
        if (next != null) items.addAll(next);
        notifyDataSetChanged();
    }

    @Override public int getCount() { return items.size(); }
    @Override public File getItem(int position) { return items.get(position); }
    @Override public long getItemId(int position) { return position; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        TextView tv = convertView instanceof TextView ? (TextView) convertView : createRowView();
        File f = items.get(position);
        boolean isDir = f.isDirectory();
        String name = f.getName();
        String label = isDir
                ? ("مجلد: " + name)
                : ("ملف: " + name + " — " + FileManagerPolicy.formatSizeArabic(f.length()));
        tv.setText(label);
        tv.setContentDescription(label);
        tv.setTextColor(isDir ? UiTheme.ACCENT : UiTheme.TEXT);
        return tv;
    }

    private TextView createRowView() {
        TextView tv = new TextView(ctx);
        tv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tv.setMinHeight(UiTheme.dp(ctx, 50));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        int h = UiTheme.dp(ctx, 12), v = UiTheme.dp(ctx, 10);
        tv.setPadding(h, v, h, v);
        tv.setBackgroundColor(UiTheme.BG);
        return tv;
    }
}
