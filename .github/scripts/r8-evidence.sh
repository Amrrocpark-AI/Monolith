#!/usr/bin/env bash

set -Eeuo pipefail

ROOT="${GITHUB_WORKSPACE:-$(pwd)}"
EVIDENCE_DIR="$ROOT/r8-evidence"
BUILD_LOG="$EVIDENCE_DIR/gradle-release-build.log"
KEYSTORE="$RUNNER_TEMP/monolith-r8-evidence.p12"

mkdir -p "$EVIDENCE_DIR"

cd "$ROOT"

cleanup() {
    STATUS=$?

    {
        echo "R8_EVIDENCE_EXIT_CODE=$STATUS"
        echo "UTC=$(date -u +%FT%TZ)"
        echo "COMMIT=${GITHUB_SHA:-unknown}"
    } > "$EVIDENCE_DIR/execution-status.txt"

    rm -f "$KEYSTORE"

    exit "$STATUS"
}

trap cleanup EXIT

echo "=== MONOLITH R8 EVIDENCE ==="

for TOOL in java gradle keytool sha256sum; do
    if ! command -v "$TOOL" >/dev/null 2>&1; then
        echo "::error::REQUIRED_TOOL_MISSING: $TOOL"
        exit 1
    fi
done

if [ ! -f "$ROOT/app/build.gradle" ]; then
    echo "::error::ANDROID_APP_GRADLE_FILE_MISSING"
    exit 1
fi

if [ ! -f "$ROOT/settings.gradle" ]; then
    echo "::error::GRADLE_SETTINGS_MISSING"
    exit 1
fi

if [ -z "${ANDROID_SDK_ROOT:-}" ]; then
    echo "::error::ANDROID_SDK_ROOT_MISSING"
    exit 1
fi

if [ ! -d "$ANDROID_SDK_ROOT/ndk/27.3.13750724" ]; then
    echo "::error::REQUIRED_NDK_MISSING"
    exit 1
fi

if [ ! -d "$ANDROID_SDK_ROOT/cmake/3.22.1" ]; then
    echo "::error::REQUIRED_CMAKE_MISSING"
    exit 1
fi

{
    echo "=== SOURCE REVISION ==="
    git rev-parse HEAD
    git status --short

    echo
    echo "=== JAVA ==="
    java -version

    echo
    echo "=== GRADLE ==="
    gradle --version

    echo
    echo "=== ANDROID SDK ==="
    echo "$ANDROID_SDK_ROOT"

    echo
    echo "=== NDK ==="
    echo "$ANDROID_SDK_ROOT/ndk/27.3.13750724"

    echo
    echo "=== CMAKE ==="
    echo "$ANDROID_SDK_ROOT/cmake/3.22.1"

    echo
    echo "=== RELEASE MINIFICATION CONFIGURATION ==="
    grep -n -A 8 -B 3 \
        'release {' "$ROOT/app/build.gradle"
} > "$EVIDENCE_DIR/environment-report.txt" 2>&1

if ! grep -Eq 'minifyEnabled[[:space:]]+true' \
    "$ROOT/app/build.gradle"; then
    echo "::error::R8_MINIFICATION_NOT_ENABLED"
    exit 1
fi

if [ -z "${KEYSTORE_FILE:-}" ]; then
    PASSWORD="$(openssl rand -hex 32)"
    ALIAS="monolith-r8-ci"

    keytool -genkeypair \
        -storetype PKCS12 \
        -keystore "$KEYSTORE" \
        -storepass "$PASSWORD" \
        -keypass "$PASSWORD" \
        -alias "$ALIAS" \
        -keyalg RSA \
        -keysize 3072 \
        -validity 3650 \
        -dname "CN=MONOLITH R8 Evidence,O=MONOLITH,C=MA" \
        -noprompt

    export KEYSTORE_FILE="$KEYSTORE"
    export KEYSTORE_PASSWORD="$PASSWORD"
    export KEY_ALIAS="$ALIAS"
fi

echo "=== BUILD RELEASE WITH R8 ==="

gradle --no-daemon --stacktrace \
    :app:assembleRelease \
    2>&1 | tee "$BUILD_LOG"

APK="$ROOT/app/build/outputs/apk/release/app-release.apk"
MAPPING_DIR="$ROOT/app/build/outputs/mapping/release"

if [ ! -s "$APK" ]; then
    echo "::error::R8_RELEASE_APK_MISSING"
    exit 1
fi

if [ ! -d "$MAPPING_DIR" ]; then
    echo "::error::R8_MAPPING_DIRECTORY_MISSING"
    exit 1
fi

if [ ! -s "$MAPPING_DIR/mapping.txt" ]; then
    echo "::error::R8_MAPPING_FILE_MISSING"
    exit 1
fi

mkdir -p "$EVIDENCE_DIR/mapping"

cp -a "$MAPPING_DIR/." "$EVIDENCE_DIR/mapping/"

if [ -d "$ROOT/app/build/outputs/logs" ]; then
    mkdir -p "$EVIDENCE_DIR/gradle-logs"
    cp -a "$ROOT/app/build/outputs/logs/." \
        "$EVIDENCE_DIR/gradle-logs/" || true
fi

cp "$APK" "$EVIDENCE_DIR/app-release.apk"

sha256sum "$APK" \
    > "$EVIDENCE_DIR/apk-sha256.txt"

find "$MAPPING_DIR" -maxdepth 2 -type f \
    -printf '%P\n' \
    | sort \
    > "$EVIDENCE_DIR/mapping-files.txt"

{
    echo "R8_STATUS=PASS"
    echo "APK_STATUS=PASS"
    echo "MAPPING_STATUS=PASS"
    echo "APK_SIZE=$(stat -c '%s' "$APK")"
    echo "MAPPING_SIZE=$(stat -c '%s' "$MAPPING_DIR/mapping.txt")"
    echo "APK_SHA256=$(sha256sum "$APK" | awk '{print $1}')"
    echo "COMMIT=${GITHUB_SHA:-unknown}"
    echo "UTC=$(date -u +%FT%TZ)"
} > "$EVIDENCE_DIR/r8-summary.txt"

echo "R8 evidence collection completed successfully."
