package com.ahmed.agyhub.mobile.browser;

import java.util.ArrayDeque;
import java.util.Deque;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Thread-safe ring buffer for recent console messages and HTTP >= 400 errors per tab. */
public final class BrowserDiagnosticsBuffer {

    private static final int MAX_ENTRIES = 50;
    private final Deque<JSONObject> consoleLogs = new ArrayDeque<>(MAX_ENTRIES);
    private final Deque<JSONObject> httpErrors = new ArrayDeque<>(MAX_ENTRIES);

    public synchronized void addConsole(String level, String msg, int line) {
        if (consoleLogs.size() >= MAX_ENTRIES) {
            consoleLogs.removeFirst();
        }
        JSONObject entry = new JSONObject();
        try {
            entry.put("level", level != null ? level : "LOG");
            entry.put("message", msg != null ? msg : "");
            entry.put("line", line);
        } catch (JSONException ignored) {
        }
        consoleLogs.addLast(entry);
    }

    public synchronized void addHttpError(int status, String url, String method) {
        if (status < 400) {
            return;
        }
        if (httpErrors.size() >= MAX_ENTRIES) {
            httpErrors.removeFirst();
        }
        JSONObject entry = new JSONObject();
        try {
            entry.put("status", status);
            entry.put("url", url != null ? url : "");
            entry.put("method", method != null ? method : "GET");
        } catch (JSONException ignored) {
        }
        httpErrors.addLast(entry);
    }

    public synchronized JSONObject toJson() throws JSONException {
        JSONArray consoles = new JSONArray();
        for (JSONObject item : consoleLogs) {
            consoles.put(item);
        }
        JSONArray errors = new JSONArray();
        for (JSONObject item : httpErrors) {
            errors.put(item);
        }
        return new JSONObject()
                .put("console_count", consoles.length())
                .put("console", consoles)
                .put("http_error_count", errors.length())
                .put("http_errors", errors);
    }

    public synchronized void clear() {
        consoleLogs.clear();
        httpErrors.clear();
    }
}
