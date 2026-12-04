package com.ahmed.agyhub.mobile.ui;

import android.app.Activity;
import android.widget.TextView;

import com.ahmed.agyhub.mobile.LinuxEnv;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class TerminalCommandRunner {

    public interface LineConsumer {
        void onLine(String line);
    }

    private final Activity activity;
    private final TextView statusText;
    private final LineConsumer lineConsumer;
    private volatile Process activeProcess = null;

    public TerminalCommandRunner(Activity activity, TextView statusText, LineConsumer lineConsumer) {
        this.activity = activity;
        this.statusText = statusText;
        this.lineConsumer = lineConsumer;
    }

    public static String wrapInTmux(String cmd) {
        String escaped = cmd.replace("'", "'\\''");
        return "if tmux has-session -t agy-bg 2>/dev/null; then "
                + "tmux send-keys -t agy-bg '" + escaped + "' Enter; "
                + "else tmux new-session -d -s agy-bg -c /root/workspace \"bash -lc '" + escaped + "; exec bash'\"; fi "
                + "&& echo 'تم إرسال الأمر إلى جلسة tmux الخلفية (agy-bg).'";
    }

    public void stopActive() {
        Process p = activeProcess;
        activeProcess = null;
        if (p != null) {
            p.destroy();
            p.destroyForcibly();
            lineConsumer.onLine("[تم إيقاف الأمر]");
            activity.runOnUiThread(() -> statusText.setText("تم إيقاف الأمر الجاري."));
        }
    }

    public void execute(String cmd) {
        if (!LinuxEnv.isInstalled(activity)) {
            statusText.setText("بيئة Debian غير مثبتة بعد.");
            lineConsumer.onLine("تنبيه: يرجى تثبيت بيئة Debian من الإعدادات أولاً.");
            return;
        }
        if (activeProcess != null) {
            statusText.setText("هناك أمر قيد التشغيل، أوقفه أولاً أو انتظر انتهاءه.");
            return;
        }
        statusText.setText("جاري تنفيذ الأمر: " + cmd);
        lineConsumer.onLine("root@debian:~# " + cmd);

        new Thread(() -> {
            String lastNonEmpty = null;
            int count = 0;
            try {
                Process p = LinuxEnv.startInteractiveCommand(activity, cmd);
                activeProcess = p;
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        lineConsumer.onLine(line);
                        count++;
                        if (!line.trim().isEmpty()) lastNonEmpty = line.trim();
                    }
                }
                int code = p.waitFor();
                final String summary = lastNonEmpty;
                final int lineCount = count;
                activity.runOnUiThread(() -> statusText.setText(code == 0
                        ? (summary != null ? "انتهى الأمر (" + lineCount + " سطر). آخر سطر: " + summary : "انتهى الأمر بنجاح بدون مخرجات.")
                        : "انتهى الأمر بكود خطأ " + code + (summary != null ? ". آخر سطر: " + summary : "")));
            } catch (Exception e) {
                lineConsumer.onLine("[خطأ] " + e.getMessage());
                activity.runOnUiThread(() -> statusText.setText("فشل تشغيل الأمر: " + e.getMessage()));
            } finally {
                activeProcess = null;
            }
        }, "agy-term-cmd").start();
    }
}
