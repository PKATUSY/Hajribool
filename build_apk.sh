#!/data/user/0/ai.antigem/files/usr/bin/bash
#
# Builds Car Race into an installable, signed APK using the Android command
# line tools that are available inside Termux:
#   aapt2, javac, d8, apksigner
#
# Usage:  bash build_apk.sh
#
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
ANDROID_JAR="${ANDROID_JAR:-$PROJECT_DIR/../sdk/android-35/android.jar}"
APP_DIR="$PROJECT_DIR/app/src/main"
BUILD_DIR="$PROJECT_DIR/build/manual"
OUT_APK="$PROJECT_DIR/CarRace.apk"
KEYSTORE="$PROJECT_DIR/keystore/debug.keystore"
mkdir -p "$PROJECT_DIR/keystore"

require() {
    if ! command -v "$1" >/dev/null 2>&1; then
        echo "Missing tool: $1  (pkg install aapt2 d8 apksigner openjdk-21 zip)"
        exit 1
    fi
}

require aapt2
require javac
require keytool
require d8
require apksigner
require zip

if [ ! -f "$ANDROID_JAR" ]; then
    echo "android.jar not found at: $ANDROID_JAR"
    echo "Set ANDROID_JAR=/path/to/android.jar and run again."
    exit 1
fi

echo "==> Cleaning build directory"
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex"

echo "==> Compiling resources"
aapt2 compile --dir "$APP_DIR/res" -o "$BUILD_DIR/res.zip"

# Gradle takes the package name from app/build.gradle, but aapt2 needs it in
# the manifest. Use a temporary copy so the source manifest stays Gradle-ready.
MANIFEST="$BUILD_DIR/AndroidManifest.xml"
sed '0,/<manifest /s//<manifest package="com.pkstudy.carrace" /' \
    "$APP_DIR/AndroidManifest.xml" > "$MANIFEST"

echo "==> Linking resources and manifest"
aapt2 link \
    -o "$BUILD_DIR/unsigned.apk" \
    -I "$ANDROID_JAR" \
    --manifest "$MANIFEST" \
    --java "$BUILD_DIR/gen" \
    --min-sdk-version 24 \
    --target-sdk-version 34 \
    --version-code 7 \
    --version-name "2.4.1" \
    "$BUILD_DIR/res.zip"

echo "==> Compiling Java sources"
find "$APP_DIR/java" "$BUILD_DIR/gen" -name '*.java' > "$BUILD_DIR/sources.txt"
javac \
    -source 8 \
    -target 8 \
    -Xlint:-options \
    -bootclasspath "$ANDROID_JAR" \
    -d "$BUILD_DIR/classes" \
    @"$BUILD_DIR/sources.txt"

echo "==> Dexing classes"
find "$BUILD_DIR/classes" -name '*.class' > "$BUILD_DIR/classes.txt"
d8 --lib "$ANDROID_JAR" --min-api 24 --output "$BUILD_DIR/dex" @"$BUILD_DIR/classes.txt"

echo "==> Packaging classes.dex"
( cd "$BUILD_DIR/dex" && zip -q "$BUILD_DIR/unsigned.apk" classes.dex )

if command -v zipalign >/dev/null 2>&1; then
    echo "==> Zip aligning"
    zipalign -f 4 "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/aligned.apk"
    mv "$BUILD_DIR/aligned.apk" "$BUILD_DIR/unsigned.apk"
fi

if [ ! -f "$KEYSTORE" ]; then
    echo "==> Creating debug signing key"
    keytool -genkeypair \
        -keystore "$KEYSTORE" \
        -storepass android \
        -keypass android \
        -alias androiddebugkey \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US" \
        -noprompt >/dev/null 2>&1
fi

echo "==> Signing APK"
apksigner sign \
    --ks "$KEYSTORE" \
    --ks-key-alias androiddebugkey \
    --ks-pass pass:android \
    --key-pass pass:android \
    --v4-signing-enabled false \
    --out "$OUT_APK" \
    "$BUILD_DIR/unsigned.apk"

echo "==> Verifying APK"
apksigner verify --print-certs "$OUT_APK" | head -5

echo
echo "APK ready: $OUT_APK"
ls -lh "$OUT_APK"
