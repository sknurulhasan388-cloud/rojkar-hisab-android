#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-35/android.jar"

BUILD_DIR="$PROJECT_DIR/build"
DIST_DIR="$PROJECT_DIR/dist"
GEN_DIR="$BUILD_DIR/gen"
CLASSES_DIR="$BUILD_DIR/classes"
RES_ZIP="$BUILD_DIR/resources.zip"
UNSIGNED_APK="$BUILD_DIR/unsigned.apk"
ALIGNED_APK="$BUILD_DIR/aligned.apk"
FINAL_APK="$DIST_DIR/RojkarHisab-offline.apk"
KEYSTORE="${KEYSTORE:-$PROJECT_DIR/rojkar-hisab-release.jks}"
KEY_ALIAS="${KEY_ALIAS:-rojkarhisab}"
KEY_PASS="${KEY_PASS:-}"

if [ -z "$KEY_PASS" ]; then
  echo "ERROR: Please set KEY_PASS environment variable before running build.sh"
  exit 1
fi

echo "=== Cleaning build directory ==="
rm -rf "$BUILD_DIR" "$DIST_DIR"
mkdir -p "$GEN_DIR" "$CLASSES_DIR" "$DIST_DIR"

echo "=== 1. Compiling resources (aapt2 compile) ==="
"$BUILD_TOOLS/aapt2" compile \
  --dir "$PROJECT_DIR/res" \
  -o "$RES_ZIP"

echo "=== 2. Linking resources & generating R.java (aapt2 link) ==="
"$BUILD_TOOLS/aapt2" link \
  -I "$ANDROID_JAR" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  -A "$PROJECT_DIR/assets" \
  --java "$GEN_DIR" \
  -o "$UNSIGNED_APK" \
  --auto-add-overlay \
  "$RES_ZIP"

echo "=== 3. Compiling Java sources (javac) ==="
JAVA_SOURCES=$(find "$PROJECT_DIR/src" "$GEN_DIR" -name "*.java")
javac \
  -source 11 -target 11 \
  -encoding UTF-8 \
  -cp "$ANDROID_JAR" \
  -d "$CLASSES_DIR" \
  $JAVA_SOURCES

echo "=== 4. Converting classes to DEX (d8) ==="
CLASS_FILES=$(find "$CLASSES_DIR" -name "*.class")
"$BUILD_TOOLS/d8" \
  --release \
  --min-api 24 \
  --lib "$ANDROID_JAR" \
  --output "$BUILD_DIR" \
  $CLASS_FILES

echo "=== 5. Packaging classes.dex into APK ==="
(
  cd "$BUILD_DIR"
  zip -j "$UNSIGNED_APK" classes.dex
)

echo "=== 6. Aligning APK (zipalign) ==="
"$BUILD_TOOLS/zipalign" -f -p 4 "$UNSIGNED_APK" "$ALIGNED_APK"

echo "=== 7. Ensuring signing keystore exists ==="
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storetype PKCS12 \
    -alias "$KEY_ALIAS" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -storepass "$KEY_PASS" \
    -keypass "$KEY_PASS" \
    -dname "CN=Rojkar Hisab Offline, OU=Personal, O=Rojkar Hisab, L=Kolkata, ST=WB, C=IN"
fi

echo "=== 8. Signing APK (apksigner v1+v2+v3) ==="
"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEY_PASS" \
  --key-pass "pass:$KEY_PASS" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$FINAL_APK" \
  "$ALIGNED_APK"

echo "=== 9. Verifying APK ==="
"$BUILD_TOOLS/apksigner" verify --verbose "$FINAL_APK"
echo "=== APK size ==="
ls -lh "$FINAL_APK"
echo "=== APK permissions ==="
"$BUILD_TOOLS/aapt2" dump badging "$FINAL_APK" | grep -E 'package:|application-label|uses-permission|sdkVersion|targetSdkVersion|launchable-activity'
