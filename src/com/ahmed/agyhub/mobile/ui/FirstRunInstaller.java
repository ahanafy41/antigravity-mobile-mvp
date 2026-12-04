package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.view.View;

import com.ahmed.agyhub.mobile.LinuxEnv;

public final class FirstRunInstaller {

    private volatile boolean busy = false;

    public void start(Activity a, FirstRunSetupPane pane, TerminalController term,
                      HubWebController hub, Runnable onSuccess) {
        if (busy) return;
        busy = true;
        a.runOnUiThread(() -> {
            pane.retryBtn.setVisibility(View.GONE);
            pane.progressBar.setProgress(2);
            pane.progressBar.setContentDescription("نسبة التجهيز: 2 بالمئة");
            pane.statusText.setText("بدأ التجهيز السريع الآن، سنبلغك فقط عند كل خطوة رئيسية...");
        });
        new Thread(() -> {
            try {
                LinuxEnv.installDebian(a, new LinuxEnv.ProgressListener() {
                    @Override public void onProgress(int pct, String headline, boolean announce) {
                        a.runOnUiThread(() -> {
                            pane.progressBar.setProgress(pct);
                            pane.progressBar.setContentDescription("نسبة التجهيز: " + pct + " بالمئة");
                            if (announce) pane.statusText.setText(headline + " (" + pct + "%)");
                        });
                        term.appendLine("[تجهيز " + pct + "%] " + headline);
                    }
                    @Override public void onDetailLog(String rawLine) { term.appendLine(rawLine); }
                });
                hub.resetLoadedUrl();
                onSuccess.run();
            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    pane.statusText.setText("تعذر إكمال التجهيز: " + e.getMessage()
                            + "\nتأكد من الإنترنت والمساحة الفاضية ثم اضغط إعادة المحاولة.");
                    pane.retryBtn.setVisibility(View.VISIBLE);
                });
                term.appendLine("[خطأ التهيئة] " + e.getMessage());
            } finally {
                busy = false;
            }
        }, "agy-first-run-setup").start();
    }
}
