package com.ahmed.agyhub.mobile.browser;

import com.ahmed.agyhub.mobile.core.BrowserJsCodec;

/**
 * Self-contained DOM/ARIA inspection and interaction scripts executed inside
 * the built-in Android WebView browser.
 */
public final class BrowserScripts {

    private BrowserScripts() {}

    public static String buildSnapshotJs(int maxElements, int maxTextChars) {
        return BrowserDomScripts.buildSnapshotJs(maxElements, maxTextChars);
    }

    public static String buildClickJs(String target) {
        return BrowserDomScripts.buildClickJs(target);
    }

    public static String buildFillJs(String target, String value, boolean submit) {
        return BrowserDomScripts.buildFillJs(target, value, submit);
    }

    public static String buildScrollJs(String direction, int amount) {
        String escD = BrowserJsCodec.escapeJsString(direction);
        return "(function(){"
                + "var d='" + escD + "',a=" + amount + ";"
                + "if(d==='top')window.scrollTo(0,0);"
                + "else if(d==='bottom')window.scrollTo(0,document.body.scrollHeight);"
                + "else if(d==='up')window.scrollBy(0,-a);"
                + "else window.scrollBy(0,a);"
                + "return JSON.stringify({ok:true,scrollY:Math.round(window.scrollY),scrollHeight:document.body.scrollHeight,innerHeight:window.innerHeight});"
                + "})();";
    }
}
