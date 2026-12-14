#!/usr/bin/env python3
"""APK Contract Verification Gate for Nexus Shell.

Validates ZIP integrity, uncompressed resources.arsc, all 8 native arm64-v8a .so libs,
manifest metadata/permissions, and LocalFileProvider registration.
"""
import re
import subprocess
import sys
import zipfile


REQUIRED_ENTRIES = [
    "AndroidManifest.xml",
    "classes.dex",
    "resources.arsc",
    "assets/a11y_fix.js",
    "assets/a11y_typeahead_core.js",
    "assets/a11y_typeahead_bridge.js",
    "assets/a11y_typeahead_ui.js",
    "assets/a11y_typeahead.js",
    "assets/antigravity_version.txt",
    "assets/plugins_catalog.json",
    "lib/arm64-v8a/libantigravity.so",
    "lib/arm64-v8a/libproot.so",
    "lib/arm64-v8a/libproot_loader.so",
    "lib/arm64-v8a/libproot_loader32.so",
    "lib/arm64-v8a/libtalloc.so",
    "lib/arm64-v8a/libandroid-shmem.so",
    "lib/arm64-v8a/libxz.so",
    "lib/arm64-v8a/liblzma.so",
]

REQUIRED_PERMISSIONS = [
    "android.permission.INTERNET",
    "android.permission.RECORD_AUDIO",
    "android.permission.CAMERA",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_WIFI_STATE",
    "android.permission.CHANGE_WIFI_STATE",
    "android.permission.QUERY_ALL_PACKAGES",
    "android.permission.REQUEST_INSTALL_PACKAGES",
    "android.permission.MANAGE_EXTERNAL_STORAGE",
    "android.permission.WRITE_SETTINGS",
]


def fail(msg: str) -> None:
    print(f"[CONTRACT FAIL] {msg}", file=sys.stderr)
    sys.exit(1)


def main() -> None:
    if len(sys.argv) != 2:
        fail("Usage: verify_apk_contract.py <path/to/app.apk>")
    apk_path = sys.argv[1]

    with zipfile.ZipFile(apk_path, "r") as zf:
        bad = zf.testzip()
        if bad is not None:
            fail(f"Corrupted ZIP entry: {bad}")

        names = set(zf.namelist())
        for req in REQUIRED_ENTRIES:
            if req not in names:
                fail(f"Missing required APK entry: {req}")

        if not any(n.endswith("ic_launcher.png") for n in names):
            fail("Missing PNG launcher icon (ic_launcher.png)")

        arsc = zf.getinfo("resources.arsc")
        if arsc.compress_type != zipfile.ZIP_STORED:
            fail(f"resources.arsc must be uncompressed (STORED), got compress_type={arsc.compress_type}")

    manifest_text = open("AndroidManifest.xml", encoding="utf-8").read()
    vc_match = re.search(r'android:versionCode="(\d+)"', manifest_text)
    vn_match = re.search(r'android:versionName="([^"]+)"', manifest_text)
    if not vc_match or not vn_match:
        fail("Could not parse versionCode/versionName from AndroidManifest.xml")
    exp_vc, exp_vn = vc_match.group(1), vn_match.group(1)

    badging = subprocess.check_output(["aapt2", "dump", "badging", apk_path], text=True)
    if "name='com.ahmed.agyhub.mobile'" not in badging:
        fail("Package ID mismatch (must stay com.ahmed.agyhub.mobile)")
    if f"versionCode='{exp_vc}'" not in badging or f"versionName='{exp_vn}'" not in badging:
        fail(f"Version mismatch (expected versionCode={exp_vc}, versionName={exp_vn})")

    for perm in REQUIRED_PERMISSIONS:
        if perm not in badging:
            fail(f"Missing required permission in manifest: {perm}")

    xmltree = subprocess.check_output(
        ["aapt2", "dump", "xmltree", apk_path, "--file", "AndroidManifest.xml"], text=True
    )
    if (
        "com.ahmed.agyhub.mobile.bridge.LocalFileProvider" not in xmltree
        and ".bridge.LocalFileProvider" not in xmltree
    ):
        fail("LocalFileProvider missing from AndroidManifest.xml")
    if "com.ahmed.agyhub.mobile.files" not in xmltree:
        fail("LocalFileProvider authority missing from AndroidManifest.xml")
    if (
        "com.ahmed.agyhub.mobile.update.UpdateApkProvider" not in xmltree
        and ".update.UpdateApkProvider" not in xmltree
    ):
        fail("UpdateApkProvider missing from AndroidManifest.xml")

    print(
        f"[CONTRACT OK] {apk_path}: ZIP intact, resources.arsc STORED, "
        f"{len(REQUIRED_ENTRIES)} core entries & 8 native libs present, "
        f"package=com.ahmed.agyhub.mobile v{exp_vn} (code {exp_vc}), "
        f"{len(REQUIRED_PERMISSIONS)} permissions + LocalFileProvider verified."
    )


if __name__ == "__main__":
    main()
