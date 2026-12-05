package com.ahmed.agyhub.mobile.core;

/**
 * Pure-JVM policy for multi-tab management and desktop viewport scripting.
 * Zero android.* or org.json.* imports.
 */
public final class BrowserTabPolicy {

    public static final int MAX_TABS = 8;
    public static final int DESKTOP_VIEWPORT_WIDTH = 1280;
    public static final String DEFAULT_TAB_TITLE = "تبويب جديد";

    private BrowserTabPolicy() {}

    public static boolean isValidTabId(String tabId) {
        if (tabId == null) return false;
        String t = tabId.trim();
        if (t.isEmpty() || t.length() > 32) return false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    public static String nextTabId(int counter) {
        return "tab-" + Math.max(1, counter);
    }

    public static boolean canOpenTab(int currentCount) {
        return currentCount >= 0 && currentCount < MAX_TABS;
    }

    public static int pickFallbackIndex(int closingIndex, int remainingCount) {
        if (remainingCount <= 0) return -1;
        if (closingIndex <= 0) return 0;
        return Math.min(closingIndex - 1, remainingCount - 1);
    }

    public static String extractHostLabel(String url) {
        if (url == null) return "";
        String s = url.trim();
        if (s.isEmpty() || "about:blank".equalsIgnoreCase(s)) return "";
        int scheme = s.indexOf("://");
        if (scheme >= 0) s = s.substring(scheme + 3);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        int query = s.indexOf('?');
        if (query >= 0) s = s.substring(0, query);
        if (s.startsWith("www.")) s = s.substring(4);
        return s.trim();
    }

    public static String formatTabLabel(int indexOneBased, String title, String url, boolean desktopMode) {
        String base = title != null ? title.replace('\r', ' ').replace('\n', ' ').trim() : "";
        if (base.isEmpty() || "about:blank".equalsIgnoreCase(base)) base = extractHostLabel(url);
        if (base.isEmpty()) base = DEFAULT_TAB_TITLE;
        if (base.length() > 18) base = base.substring(0, 17) + "…";
        String tag = desktopMode ? " [PC]" : "";
        return Math.max(1, indexOneBased) + ": " + base + tag;
    }

    public static String buildDesktopViewportScript(boolean desktopMode) {
        String content = desktopMode
                ? "width=" + DESKTOP_VIEWPORT_WIDTH + ", initial-scale=0.35, maximum-scale=3.0, user-scalable=yes"
                : "width=device-width, initial-scale=1.0";
        return "(function(){try{"
                + "var m=document.querySelector('meta[name=\"viewport\"]');"
                + "if(!m){m=document.createElement('meta');m.name='viewport';"
                + "(document.head||document.documentElement).appendChild(m);}"
                + "m.setAttribute('content','" + content + "');"
                + "window.dispatchEvent(new Event('resize'));"
                + "}catch(e){}})();";
    }

    public static boolean isAgentOwned(String owner) {
        return owner != null && "agent".equalsIgnoreCase(owner.trim());
    }
}
