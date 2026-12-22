package com.ahmed.agyhub.mobile.core;

import java.util.Map;

/**
 * Centralized defaults for Debian proot environment tools, limits, and agent guide.
 */
public final class LinuxEnvConfigDefaults {

    public static final String EXTRA_AGENT_APT = "ripgrep fd-find gh procps lsof";
    public static final String PAGER_VALUE = "cat";
    public static final String MAKE_FLAGS_VALUE = "-j2";
    public static final String NODE_OPTIONS_VALUE =
            "--max-old-space-size=1024 --dns-result-order=ipv4first";
    public static final String SHM_SUBDIR = "shm";
    public static final String GEMINI_GUIDE_FILENAME = "GEMINI.md";

    private LinuxEnvConfigDefaults() {}

    public static void applyProotEnv(Map<String, String> env) {
        if (env == null) {
            return;
        }
        env.put("PAGER", PAGER_VALUE);
        env.put("GIT_PAGER", PAGER_VALUE);
        env.put("MAKEFLAGS", MAKE_FLAGS_VALUE);
    }

    public static String buildDefaultGeminiGuide() {
        return "# Antigravity Mobile Environment (Debian 13 ARM64 / proot)\n\n"
                + "## Storage Paths\n"
                + "- Workspace: `/root/workspace`\n"
                + "- Internal storage: `/sdcard`\n"
                + "- Removable SD (if present): `/ext_sd`\n\n"
                + "## Android Bridge (`agy-android`)\n"
                + "Available commands: `battery`, `network`, `clip-get`, `clip-set`, "
                + "`notify`, `open`, `torch`, `vibrate`, `location`, `volume`, `tts`, "
                + "`wakelock`, `toast`, `sensors`, `sensor`, `mic`, `brightness`, "
                + "`photo`, `wifi-info`, `wifi-scan`, `dialog`, `apps`, `launch`.\n\n"
                + "## Runtime Constraints\n"
                + "- Architecture: `aarch64` inside Android `proot` (no systemd or Docker daemon).\n"
                + "- Non-interactive pagers (`PAGER=cat`, `GIT_PAGER=cat`) and `MAKEFLAGS=-j2` "
                + "are preconfigured to avoid hangs and OOM kills.\n"
                + "- Storage I/O: work inside `/root/workspace`; avoid heavy I/O or `git` on "
                + "`/sdcard` (~21x slower via FUSE+proot).\n"
                + "- Processes: use `ps -eo pid,ppid,pcpu,pmem,rss,comm` instead of `ps aux` "
                + "inside `proot`.\n"
                + "- Android Bridge: prefer direct `android-bridge` MCP tools when available "
                + "before falling back to `agy-android`.\n";
    }
}
