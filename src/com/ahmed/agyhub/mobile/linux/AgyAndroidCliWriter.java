package com.ahmed.agyhub.mobile.linux;

import android.system.ErrnoException;
import android.system.Os;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Generates /usr/local/bin/agy-android CLI wrapper inside Debian rootfs.
 */
public final class AgyAndroidCliWriter {

    private AgyAndroidCliWriter() {}

    public static void writeCliScript(File rootfs) throws IOException {
        File localBin = new File(rootfs, "usr/local/bin");
        //noinspection ResultOfMethodCallIgnored
        localBin.mkdirs();
        File cliFile = new File(localBin, "agy-android");
        try (FileWriter fw = new FileWriter(cliFile)) {
            fw.write("#!/bin/sh\nset -e\n");
            fw.write("if [ ! -f /tmp/.agy_bridge_env ]; then echo 'Android Bridge env not ready' >&2; exit 1; fi\n");
            fw.write(". /tmp/.agy_bridge_env\n");
            fw.write("BASE=\"http://127.0.0.1:${AGY_BRIDGE_PORT}\"\n");
            fw.write("AUTH=\"Authorization: Bearer ${AGY_BRIDGE_TOKEN}\"\n");
            fw.write("CMD=\"${1:-help}\"\n");
            fw.write("case \"$CMD\" in\n");
            fw.write("  battery) curl -sS -H \"$AUTH\" \"$BASE/api/battery\"; echo ;;\n");
            fw.write("  network) curl -sS -H \"$AUTH\" \"$BASE/api/network\"; echo ;;\n");
            fw.write("  clip-get) curl -sS -H \"$AUTH\" \"$BASE/api/clipboard\"; echo ;;\n");
            fw.write("  clip-set) shift; TXT=\"$*\"; P=$(python3 -c 'import json,sys; print(json.dumps({\"text\": sys.argv[1]}))' \"$TXT\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$P\" \"$BASE/api/clipboard\"; echo ;;\n");
            fw.write("  notify) TITLE=\"${2:-Antigravity}\"; MSG=\"${3:-Done}\"; P=$(python3 -c 'import json,sys; print(json.dumps({\"title\": sys.argv[1], \"message\": sys.argv[2]}))' \"$TITLE\" \"$MSG\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$P\" \"$BASE/api/notify\"; echo ;;\n");
            fw.write("  open) TARGET=\"${2:-}\"; P=$(python3 -c 'import json,sys; print(json.dumps({\"target\": sys.argv[1]}))' \"$TARGET\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$P\" \"$BASE/api/open\"; echo ;;\n");
            fw.write("  torch) VAL=\"${2:-on}\"; [ \"$VAL\" = \"off\" ] || [ \"$VAL\" = \"false\" ] && B=false || B=true; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"{\\\"enabled\\\":$B}\" \"$BASE/api/torch\"; echo ;;\n");
            fw.write("  vibrate) DUR=\"${2:-300}\"; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"{\\\"duration_ms\\\":$DUR}\" \"$BASE/api/vibrate\"; echo ;;\n");
            fw.write("  location) curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d '{}' \"$BASE/api/location\"; echo ;;\n");
            fw.write("  volume) S=\"${2:-all}\"; P=\"${3:-}\"; if [ -n \"$P\" ]; then D=\"{\\\"stream\\\":\\\"$S\\\",\\\"percent\\\":$P}\"; else D=\"{\\\"stream\\\":\\\"$S\\\"}\"; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/volume\"; echo ;;\n");
            fw.write("  tts) shift; TXT=\"$*\"; P=$(python3 -c 'import json,sys; print(json.dumps({\"text\": sys.argv[1]}))' \"$TXT\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$P\" \"$BASE/api/tts\"; echo ;;\n");
            fw.write("  wakelock) VAL=\"${2:-}\"; if [ -z \"$VAL\" ]; then D='{}'; elif [ \"$VAL\" = \"off\" ] || [ \"$VAL\" = \"false\" ]; then D='{\"enabled\":false}'; else D='{\"enabled\":true}'; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/wakelock\"; echo ;;\n");
            fw.write("  toast) shift; TXT=\"$*\"; P=$(python3 -c 'import json,sys; print(json.dumps({\"message\": sys.argv[1]}))' \"$TXT\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$P\" \"$BASE/api/toast\"; echo ;;\n");
            fw.write("  sensors) curl -sS -H \"$AUTH\" \"$BASE/api/sensors\"; echo ;;\n");
            fw.write("  sensor) S=\"${2:-accelerometer}\"; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"{\\\"sensor\\\":\\\"$S\\\"}\" \"$BASE/api/sensor\"; echo ;;\n");
            fw.write("  mic) ACT=\"${2:-status}\"; OUT=\"${3:-}\"; if [ -n \"$OUT\" ]; then D=\"{\\\"action\\\":\\\"$ACT\\\",\\\"output_path\\\":\\\"$OUT\\\"}\"; else D=\"{\\\"action\\\":\\\"$ACT\\\"}\"; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/mic\"; echo ;;\n");
            fw.write("  brightness) V=\"${2:-}\"; if [ -z \"$V\" ]; then D='{}'; elif [ \"$V\" = \"auto\" ]; then D='{\"mode\":\"auto\"}'; else D=\"{\\\"percent\\\":$V}\"; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/brightness\"; echo ;;\n");
            fw.write("  photo) F=\"${2:-back}\"; OUT=\"${3:-}\"; if [ -n \"$OUT\" ]; then D=\"{\\\"facing\\\":\\\"$F\\\",\\\"output_path\\\":\\\"$OUT\\\"}\"; else D=\"{\\\"facing\\\":\\\"$F\\\"}\"; fi; curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$D\" \"$BASE/api/photo\"; echo ;;\n");
            fw.write("  wifi-info) curl -sS -H \"$AUTH\" \"$BASE/api/wifi/info\"; echo ;;\n");
            fw.write("  wifi-scan) curl -sS -H \"$AUTH\" \"$BASE/api/wifi/scan\"; echo ;;\n");
            fw.write("  dialog) TYPE=\"${2:-confirm}\"; TITLE=\"${3:-Antigravity}\"; MSG=\"${4:-}\"; P=$(python3 -c 'import json,sys; print(json.dumps({\"type\": sys.argv[1], \"title\": sys.argv[2], \"message\": sys.argv[3]}))' \"$TYPE\" \"$TITLE\" \"$MSG\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$P\" \"$BASE/api/dialog\"; echo ;;\n");
            fw.write("  apps) Q=\"${2:-}\"; P=$(python3 -c 'import json,sys; print(json.dumps({\"query\": sys.argv[1]}))' \"$Q\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$P\" \"$BASE/api/apps\"; echo ;;\n");
            fw.write("  launch) PKG=\"${2:-}\"; P=$(python3 -c 'import json,sys; print(json.dumps({\"package_name\": sys.argv[1]}))' \"$PKG\"); curl -sS -X POST -H \"$AUTH\" -H 'Content-Type: application/json' -d \"$P\" \"$BASE/api/apps/launch\"; echo ;;\n");
            fw.write("  *) echo 'Usage: agy-android {battery|network|clip-get|clip-set|notify|open|torch|vibrate|location|volume|tts|wakelock|toast|sensors|sensor|mic|brightness|photo|wifi-info|wifi-scan|dialog|apps|launch}' ;;\n");
            fw.write("esac\n");
        }
        try { Os.chmod(cliFile.getAbsolutePath(), 0755); } catch (ErrnoException ignored) {}
    }
}
