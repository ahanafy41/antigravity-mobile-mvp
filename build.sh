#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

ANTIGRAVITY_BIN="${ANTIGRAVITY_BIN:-/data/data/com.termux/files/usr/bin/antigravity}"
if [[ ! -f "$ANTIGRAVITY_BIN" ]]; then
  echo "ERROR: Antigravity binary not found at $ANTIGRAVITY_BIN" >&2
  exit 1
fi

ANDROID_JAR="${ANDROID_JAR:-}"
if [[ -z "$ANDROID_JAR" ]]; then
  for candidate in \
    "$PROJECT_DIR/build/android.jar" \
    "${PREFIX:-/data/data/com.termux/files/usr}/share/aapt/android.jar" \
    "${PREFIX:-/data/data/com.termux/files/usr}/share/android/android.jar"; do
    if [[ -f "$candidate" ]]; then
      ANDROID_JAR="$candidate"
      break
    fi
  done
fi
if [[ -z "$ANDROID_JAR" ]]; then
  ANDROID_JAR="$(find "${PREFIX:-/data/data/com.termux/files/usr}" -name "android.jar" 2>/dev/null | head -n 1 || true)"
fi
if [[ -z "$ANDROID_JAR" || ! -f "$ANDROID_JAR" ]]; then
  echo "ERROR: android.jar not found" >&2
  exit 1
fi

echo "Using ANDROID_JAR=$ANDROID_JAR"

rm -rf build/res.zip build/gen build/classes build/dex build/stage build/unaligned.apk build/aligned.apk
mkdir -p build/gen build/classes build/dex build/stage/lib/arm64-v8a dist

echo "[1/7] Compiling resources with aapt2..."
aapt2 compile --dir res -o build/res.zip

echo "[2/7] Linking resources and manifest..."
aapt2 link \
  -o build/unaligned.apk \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  -A assets \
  --min-sdk-version 26 \
  --target-sdk-version 33 \
  --java build/gen \
  build/res.zip

echo "[3/7] Compiling Java sources..."
mapfile -t JAVA_FILES < <(find src -name '*.java' | sort)
javac -source 11 -target 11 -Xlint:-options \
  -classpath "$ANDROID_JAR" \
  -d build/classes \
  build/gen/com/ahmed/agyhub/mobile/R.java \
  "${JAVA_FILES[@]}"

echo "[4/7] Translating bytecode to DEX with d8..."
mapfile -t CLASS_FILES < <(find build/classes -name '*.class')
d8 --min-api 26 --lib "$ANDROID_JAR" --output build/dex "${CLASS_FILES[@]}"

echo "[5/7] Packaging classes.dex and native arm64-v8a libraries..."
cp "$ANTIGRAVITY_BIN" build/stage/lib/arm64-v8a/libantigravity.so
chmod 0755 build/stage/lib/arm64-v8a/libantigravity.so

if [[ -n "${EXTRA_LIBS_DIR:-}" && -d "${EXTRA_LIBS_DIR}" ]]; then
  for sofile in "${EXTRA_LIBS_DIR}"/lib*.so; do
    if [[ -f "$sofile" ]]; then
      cp "$sofile" build/stage/lib/arm64-v8a/
      chmod 0755 "build/stage/lib/arm64-v8a/$(basename "$sofile")"
    fi
  done
fi

cp build/dex/classes.dex build/stage/classes.dex
(cd build/stage && zip -6 ../unaligned.apk classes.dex lib/arm64-v8a/*.so)

echo "[6/7] Aligning APK with zipalign..."
zipalign -f -p 4 build/unaligned.apk build/aligned.apk

if [[ ! -f build/debug.keystore ]]; then
  echo "Generating debug keystore..."
  keytool -genkeypair -v \
    -keystore build/debug.keystore \
    -storepass android \
    -alias androiddebugkey \
    -keypass android \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Antigravity MVP,O=Ahmed,C=EG"
fi

echo "[7/7] Signing APK with apksigner..."
apksigner sign \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --ks build/debug.keystore \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out dist/Antigravity-MVP.apk \
  build/aligned.apk

if [[ -d /sdcard/Download && -w /sdcard/Download ]]; then
  cp dist/Antigravity-MVP.apk /sdcard/Download/Antigravity-MVP.apk
  echo "Copied APK to /sdcard/Download/Antigravity-MVP.apk"
fi

ls -lh dist/Antigravity-MVP.apk
