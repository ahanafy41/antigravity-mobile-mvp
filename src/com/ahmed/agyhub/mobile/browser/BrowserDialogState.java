package com.ahmed.agyhub.mobile.browser;

import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import org.json.JSONException;
import org.json.JSONObject;

/** Tracks pending JS alert/confirm/prompt dialogs and auto-resolution mode per tab. */
public final class BrowserDialogState {

    private String autoMode = "none";
    private String pendingType = "";
    private String pendingMessage = "";
    private String pendingDefault = "";
    private JsResult pendingResult;

    public synchronized void setAutoMode(String mode) {
        if ("accept".equals(mode) || "dismiss".equals(mode) || "none".equals(mode)) this.autoMode = mode;
    }

    public synchronized void onJsDialog(String type, String msg, String defVal, JsResult res) {
        if (res == null) return;
        if ("accept".equals(autoMode)) { confirmResult(res, defVal); return; }
        if ("dismiss".equals(autoMode)) { res.cancel(); return; }
        if (pendingResult != null) pendingResult.cancel();
        pendingType = type != null ? type : "alert";
        pendingMessage = msg != null ? msg : "";
        pendingDefault = defVal != null ? defVal : "";
        pendingResult = res;
    }

    public synchronized boolean resolve(String action, String promptText) {
        if (pendingResult == null) return false;
        JsResult target = pendingResult;
        String fallback = pendingDefault;
        clearFields();
        if ("dismiss".equals(action)) target.cancel();
        else confirmResult(target, promptText != null ? promptText : fallback);
        return true;
    }

    public synchronized JSONObject getPendingJson() throws JSONException {
        JSONObject out = new JSONObject().put("pending", pendingResult != null).put("auto_mode", autoMode);
        if (pendingResult != null) out.put("type", pendingType).put("message", pendingMessage).put("default_prompt", pendingDefault);
        return out;
    }

    public synchronized void clear() {
        if (pendingResult != null) pendingResult.cancel();
        clearFields();
    }

    private void clearFields() { pendingType = ""; pendingMessage = ""; pendingDefault = ""; pendingResult = null; }

    private static void confirmResult(JsResult res, String text) {
        if (res instanceof JsPromptResult) ((JsPromptResult) res).confirm(text != null ? text : "");
        else res.confirm();
    }
}
