package com.ahmed.agyhub.mobile.browser;

import java.lang.ref.WeakReference;

/**
 * Process-local registry linking the live MainActivity InAppBrowserController
 * to the background AndroidBridgeServer MCP tools without leaking Activity references.
 */
public final class BrowserRegistry {

    private static volatile WeakReference<InAppBrowserController> controllerRef = new WeakReference<>(null);
    private static volatile Runnable showTabCallback;

    private BrowserRegistry() {}

    public static void register(InAppBrowserController controller, Runnable onShowTab) {
        controllerRef = new WeakReference<>(controller);
        showTabCallback = onShowTab;
    }

    public static void unregister(InAppBrowserController controller) {
        if (controllerRef.get() == controller) {
            controllerRef = new WeakReference<>(null);
            showTabCallback = null;
        }
    }

    public static InAppBrowserController getController() {
        return controllerRef.get();
    }

    public static void requestShowTab() {
        Runnable r = showTabCallback;
        if (r != null) r.run();
    }
}
