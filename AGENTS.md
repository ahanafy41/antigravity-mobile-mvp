# Antigravity Mobile MVP — Workspace Rules

Read and follow `ARCHITECTURE_RULES.md` for all code and release work in this repository.

## Release & Version Sync (Mandatory)

- **App Version Must Track CLI Updates**: Whenever the upstream Google `antigravity` CLI (`android_arm64.json`) updates to a new version, you MUST also bump `android:versionCode` and `android:versionName` in `AndroidManifest.xml`, update `assets/antigravity_version.txt`, commit/push, and publish a **new** GitHub Release tag via `build-apk.yml`.
- **Never Reuse Release Tags for New CLI Builds**: `AppUpdateManager` compares the installed `versionName` against the GitHub Release `tag_name`. Uploading a newer CLI into an existing tag prevents the in-app updater from detecting the update.

## Git & GitHub CLI Environment

- If `git push` hangs or errors on `/data/data/com.termux/files/usr/bin/gh: not found`, override the credential helper with:
  `git -c credential.helper='!/usr/bin/gh auth git-credential' push origin <branch>`
