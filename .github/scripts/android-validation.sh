
#!/usr/bin/env bash
set -Eeuo pipefail

mkdir -p "$TEST_DIR"

{
  echo "STATUS=INCOMPLETE"
  echo "REASON=VALIDATION_NOT_COMPLETED"
  echo "INSTALLATION=NOT_CONFIRMED"
  echo "DATA_PRESERVATION=NOT_CONFIRMED"
} > "$TEST_DIR/UPGRADE_STATUS.txt"

collect_failure() {
  STATUS=$?
  trap - EXIT

  if [ "$STATUS" -ne 0 ]; then
    {
      echo "STATUS=FAIL"
      echo "EXIT_CODE=$STATUS"
      echo "VALIDATION=INCOMPLETE"
      echo "UPGRADE_STATUS=INCOMPLETE"
      echo "CAUSE=SEE_FAILURE_DIAGNOSTICS"
    } > "$TEST_DIR/VALIDATION_FAILURE.txt"

    echo "=== ANDROID VALIDATION FAILURE ==="
    echo "Exit code: $STATUS"

    adb logcat -d -b all \
      > "$TEST_DIR/failure-logcat.txt" 2>&1 || true

    adb shell dumpsys package com.monolith \
      > "$TEST_DIR/failure-package-state.txt" 2>&1 || true

    adb shell getprop \
      > "$TEST_DIR/failure-device-properties.txt" 2>&1 || true

    echo "Failure evidence captured."
  fi

  exit "$STATUS"
}

trap collect_failure EXIT

echo "=== MONOLITH ANDROID VALIDATION ==="

echo "Running MONOLITH database instrumentation tests..."

if gradle --no-daemon --stacktrace connectedDebugAndroidTest \
  > "$TEST_DIR/android-instrumentation.log" 2>&1; then
  cat "$TEST_DIR/android-instrumentation.log"
  echo "Database instrumentation tests passed."
else
  TEST_STATUS=$?
  cat "$TEST_DIR/android-instrumentation.log"
  echo "ANDROID_INSTRUMENTATION_STATUS=FAIL"
  echo "ANDROID_INSTRUMENTATION_EXIT_CODE=$TEST_STATUS"
  echo "::error::ANDROID_INSTRUMENTATION_TESTS_FAILED"
  exit "$TEST_STATUS"
fi

# Instrumentation installs the debug variant. Remove that CI-only installation
# before testing the published APK lifecycle on this disposable emulator.
if adb shell pm list packages | tr -d '\r' | grep -Fxq 'package:com.monolith'; then
  adb uninstall com.monolith | tee "$TEST_DIR/instrumentation-app-uninstall.txt"
fi

if adb shell pm list packages | tr -d '\r' | grep -Fxq 'package:com.monolith'; then
  echo "::error::INSTRUMENTATION_APP_REMAINS_INSTALLED"
  exit 1
fi

adb wait-for-device

BOOT_STATUS="$(adb shell getprop sys.boot_completed | tr -d '\r')"
if [ "$BOOT_STATUS" != "1" ]; then
  echo "::error::ANDROID_EMULATOR_NOT_BOOTED"
  exit 1
fi

ABILIST="$(adb shell getprop ro.product.cpu.abilist | tr -d '\r')"
echo "Emulator ABI list: $ABILIST"

# Do not require arm64-v8a in the emulator ABI list.
# API 35 x86_64 may run ARM64-only applications through ABI translation.
# Actual installation and launch are the acceptance tests.

BUILD_TOOLS_VERSION="$(
  find "$ANDROID_SDK_ROOT/build-tools" \
    -mindepth 1 -maxdepth 1 -type d \
    -printf '%f\n' | sort -V | tail -n 1
)"

BUILD_TOOLS="$ANDROID_SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION"
AAPT="$BUILD_TOOLS/aapt"
APKSIGNER="$BUILD_TOOLS/apksigner"

test -x "$AAPT"
test -x "$APKSIGNER"
test -s "$APK_PATH"

"$APKSIGNER" verify "$APK_PATH"

"$AAPT" dump badging "$APK_PATH" \
  > "$TEST_DIR/candidate-metadata.txt"

NEW_VERSION="$(
  sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" \
    "$TEST_DIR/candidate-metadata.txt" | head -n 1
)"

NEW_VERSION_NAME="$(
  sed -n "s/.*versionName='\([^']*\)'.*/\1/p" \
    "$TEST_DIR/candidate-metadata.txt" | head -n 1
)"

if [ -z "$NEW_VERSION_NAME" ]; then
  echo "::error::APK_VERSION_NAME_UNREADABLE"
  exit 1
fi

if [ "$NEW_VERSION" != "$EXPECTED_VERSION_CODE" ]; then
  echo "::error::APK_VERSION_CHANGED_AFTER_VALIDATION"
  exit 1
fi

PREVIOUS_TAG=""

if [ "$IS_RELEASE_RUN" = "true" ]; then
  echo "Resolving mandatory upgrade baseline..."

  PREVIOUS_TAG="$(
    gh release list \
      --repo "$GITHUB_REPOSITORY" \
      --exclude-drafts \
      --exclude-pre-releases \
      --limit 1 \
      --json tagName \
      --jq '.[0].tagName // empty'
  )"

  if [ -z "$PREVIOUS_TAG" ]; then
    echo "::error::RELEASE_UPGRADE_BASELINE_MISSING"
    echo "A release cannot pass without a previous published APK."
    exit 1
  fi

  echo "Upgrade baseline: $PREVIOUS_TAG"
fi

if [ -n "$PREVIOUS_TAG" ]; then
  mkdir -p "$TEST_DIR/previous"

  gh release download "$PREVIOUS_TAG" \
    --repo "$GITHUB_REPOSITORY" \
    --pattern 'app-*.apk' \
    --dir "$TEST_DIR/previous"

  if [ -s "$TEST_DIR/previous/app-release.apk" ]; then
    OLD_APK="$TEST_DIR/previous/app-release.apk"
  elif [ -s "$TEST_DIR/previous/app-debug.apk" ]; then
    OLD_APK="$TEST_DIR/previous/app-debug.apk"
  else
    echo "::error::PREVIOUS_RELEASE_APK_NOT_FOUND"
    exit 1
  fi

  test -s "$OLD_APK"
  "$APKSIGNER" verify "$OLD_APK"

  "$AAPT" dump badging "$OLD_APK" \
    > "$TEST_DIR/previous-metadata.txt"

  OLD_PACKAGE="$(
    sed -n "s/^package: name='\([^']*\)'.*/\1/p" \
      "$TEST_DIR/previous-metadata.txt" | head -n 1
  )"

  NEW_PACKAGE="$(
    sed -n "s/^package: name='\([^']*\)'.*/\1/p" \
      "$TEST_DIR/candidate-metadata.txt" | head -n 1
  )"

  if [ "$OLD_PACKAGE" != "com.monolith" ] || \
     [ "$NEW_PACKAGE" != "com.monolith" ]; then
    echo "::error::UPGRADE_PACKAGE_ID_MISMATCH"
    exit 1
  fi

  OLD_VERSION="$(
    sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" \
      "$TEST_DIR/previous-metadata.txt" | head -n 1
  )"

  OLD_VERSION_NAME="$(
    sed -n "s/.*versionName='\([^']*\)'.*/\1/p" \
      "$TEST_DIR/previous-metadata.txt" | head -n 1
  )"

  if [ -z "$OLD_VERSION" ] || \
     [ "$NEW_VERSION" -le "$OLD_VERSION" ]; then
    echo "::error::UPGRADE_VERSION_CODE_NOT_INCREASING"
    exit 1
  fi

  if [ -z "$OLD_VERSION_NAME" ]; then
    echo "::error::PREVIOUS_APK_VERSION_NAME_UNREADABLE"
    exit 1
  fi

  HIGHEST_VERSION_NAME="$(
    printf '%s\n%s\n' "$OLD_VERSION_NAME" "$NEW_VERSION_NAME" \
      | sort -V | tail -n 1
  )"

  if [ "$NEW_VERSION_NAME" = "$OLD_VERSION_NAME" ] || \
     [ "$HIGHEST_VERSION_NAME" != "$NEW_VERSION_NAME" ]; then
    echo "::error::UPGRADE_VERSION_NAME_NOT_INCREASING"
    echo "Previous: $OLD_VERSION_NAME"
    echo "Candidate: $NEW_VERSION_NAME"
    exit 1
  fi

  echo "Version name transition: $OLD_VERSION_NAME -> $NEW_VERSION_NAME"

  OLD_CERT="$(
    "$APKSIGNER" verify --print-certs "$OLD_APK" 2>&1 \
      | awk -F': ' '/certificate SHA-256 digest:/ {print $2; exit}' \
      | tr -d ':' | tr '[:upper:]' '[:lower:]'
  )"

  NEW_CERT="$(
    "$APKSIGNER" verify --print-certs "$APK_PATH" 2>&1 \
      | awk -F': ' '/certificate SHA-256 digest:/ {print $2; exit}' \
      | tr -d ':' | tr '[:upper:]' '[:lower:]'
  )"

  if [ -z "$OLD_CERT" ] || \
     [ -z "$NEW_CERT" ] || \
     [ "$OLD_CERT" != "$NEW_CERT" ]; then
    echo "::error::UPGRADE_SIGNING_CERTIFICATE_MISMATCH"
    exit 1
  fi

  # Audit historical signing cohorts, not just the newest published APK.
  # v1.0.769 used a per-run debug key; it is reported but is not a stable-key gate.
  HISTORY_DIR="$TEST_DIR/signing-history"
  mkdir -p "$HISTORY_DIR"
  HISTORY_REPORT="$TEST_DIR/signing-history.tsv"
  printf 'tag\\tversionCode\\tversionName\\tcertificate_sha256\\tstatus\\n' > "$HISTORY_REPORT"

  for HISTORY_TAG in v1.0.769 v1.0.1208 v1.0.1388 v1.0.1784 v1.0.1880; do
    HISTORY_TAG_DIR="$HISTORY_DIR/$HISTORY_TAG"
    mkdir -p "$HISTORY_TAG_DIR"

    gh release download "$HISTORY_TAG" \
      --repo "$GITHUB_REPOSITORY" \
      --pattern 'app-*.apk' \
      --dir "$HISTORY_TAG_DIR"

    HISTORY_APK="$(find "$HISTORY_TAG_DIR" -maxdepth 1 -type f -name 'app-*.apk' -print -quit)"
    if [ -z "$HISTORY_APK" ] || [ ! -s "$HISTORY_APK" ]; then
      echo "::error::HISTORICAL_APK_MISSING:$HISTORY_TAG"
      exit 1
    fi

    "$APKSIGNER" verify "$HISTORY_APK"
    "$AAPT" dump badging "$HISTORY_APK" > "$HISTORY_TAG_DIR/metadata.txt"

    HISTORY_PACKAGE="$(sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" "$HISTORY_TAG_DIR/metadata.txt" | head -n 1)"
    HISTORY_VERSION_CODE="$(sed -n "s/.*versionCode='\\([0-9]*\\)'.*/\\1/p" "$HISTORY_TAG_DIR/metadata.txt" | head -n 1)"
    HISTORY_VERSION_NAME="$(sed -n "s/.*versionName='\\([^']*\\)'.*/\\1/p" "$HISTORY_TAG_DIR/metadata.txt" | head -n 1)"
    HISTORY_CERT="$( "$APKSIGNER" verify --print-certs "$HISTORY_APK" 2>&1 | awk -F': ' '/certificate SHA-256 digest:/ {print $2; exit}' | tr -d ':' | tr '[:upper:]' '[:lower:]' )"

    if [ "$HISTORY_PACKAGE" != "com.monolith" ] || [ -z "$HISTORY_CERT" ]; then
      echo "::error::HISTORICAL_APK_IDENTITY_INVALID:$HISTORY_TAG"
      exit 1
    fi

    if [ "$HISTORY_CERT" = "$NEW_CERT" ]; then
      HISTORY_STATUS="MATCH"
    else
      HISTORY_STATUS="MISMATCH"
    fi

    printf '%s\\t%s\\t%s\\t%s\\t%s\\n' \
      "$HISTORY_TAG" "$HISTORY_VERSION_CODE" "$HISTORY_VERSION_NAME" "$HISTORY_CERT" "$HISTORY_STATUS" \
      >> "$HISTORY_REPORT"

    if [ "$HISTORY_TAG" != "v1.0.769" ] && [ "$HISTORY_STATUS" != "MATCH" ]; then
      echo "::error::STABLE_HISTORICAL_SIGNING_CERTIFICATE_MISMATCH:$HISTORY_TAG"
      exit 1
    fi
  done

  echo "Historical signing audit:"
  cat "$HISTORY_REPORT"

  echo "Installing previously published APK..."
  adb install "$OLD_APK" \
    | tee "$TEST_DIR/previous-install.txt"

  echo "Launching previous installation..."
  adb shell am force-stop com.monolith

  adb shell am start -W \
    -n com.monolith/.SplashActivity \
    | tee "$TEST_DIR/previous-launch.txt"

    echo "Creating upgrade data-preservation marker..."

  adb shell run-as com.monolith mkdir -p files/ci-upgrade-test

  printf '%s' "MONOLITH_UPGRADE_OK" \
    | adb exec-in run-as com.monolith tee files/ci-upgrade-test/marker \
    > /dev/null

  adb shell run-as com.monolith test -s files/ci-upgrade-test/marker || {
    echo "::error::UPGRADE_MARKER_CREATION_FAILED"
    exit 1
  }
  echo "Installing new APK over old installation..."
  adb install -r "$APK_PATH" \
    | tee "$TEST_DIR/update-install.txt"
else
  echo "No previous release: upgrade test NOT RUN."
  echo "Testing clean installation."
  adb install "$APK_PATH" \
    | tee "$TEST_DIR/fresh-install.txt"
fi

echo "Verifying installed package..."

adb shell pm path com.monolith \
  | grep -q '^package:' || {
    echo "::error::PACKAGE_NOT_INSTALLED"
    exit 1
  }

adb shell dumpsys package com.monolith \
  > "$TEST_DIR/installed-package.txt"

grep -Eq "versionCode=$NEW_VERSION([[:space:]]|$)" \
  "$TEST_DIR/installed-package.txt" || {
    echo "::error::INSTALLED_VERSION_MISMATCH"
    exit 1
  }

if [ -n "$PREVIOUS_TAG" ]; then
  MARKER="$(
    adb shell run-as com.monolith \
      cat files/ci-upgrade-test/marker | tr -d '\r'
  )"

  if [ "$MARKER" != "MONOLITH_UPGRADE_OK" ]; then
    echo "::error::UPGRADE_DATA_PRESERVATION_FAILED"
    exit 1
  fi
fi

echo "Launching candidate application..."

adb shell am force-stop com.monolith

adb shell am start -W \
  -n com.monolith/.SplashActivity \
  | tee "$TEST_DIR/candidate-launch.txt"

sleep 10

PID="$(adb shell pidof com.monolith | tr -d '\r' || true)"

if [ -z "$PID" ]; then
  echo "::error::APPLICATION_PROCESS_NOT_RUNNING"
  exit 1
fi

adb shell dumpsys activity activities \
  > "$TEST_DIR/foreground-activity.txt"

if ! grep -E \
  'mResumedActivity|topResumedActivity' \
  "$TEST_DIR/foreground-activity.txt" \
  | grep -q 'com.monolith/'; then
  echo "::error::APPLICATION_NOT_IN_FOREGROUND"
  cat "$TEST_DIR/foreground-activity.txt"
  exit 1
fi

adb logcat -d -b all > "$TEST_DIR/success-logcat.txt"

if grep -Ei \
  "FATAL EXCEPTION|UnsatisfiedLinkError|dlopen failed|cannot locate symbol" \
  "$TEST_DIR/success-logcat.txt" \
  | tail -n 40 > "$TEST_DIR/native-and-crash-errors.txt"; then

  if [ -s "$TEST_DIR/native-and-crash-errors.txt" ]; then
    echo "::error::APPLICATION_STARTUP_OR_NATIVE_LIBRARY_ERROR"
    cat "$TEST_DIR/native-and-crash-errors.txt"
    exit 1
  fi
fi

{
  echo "## Android installation and launch: PASS"
  echo "- API level: 35"
  echo "- Emulator architecture: x86_64"
  echo "- Emulator reported ABIs: $ABILIST"
  echo "- Candidate native ABI: arm64-v8a"
  echo "- Installed version: $NEW_VERSION"
  echo "- Process ID: $PID"

  if [ -n "$PREVIOUS_TAG" ]; then
    {
      echo "STATUS=PASS"
      echo "SOURCE_TAG=$PREVIOUS_TAG"
      echo "INSTALLATION=PASS"
      echo "DATA_PRESERVATION=PASS"
    } > "$TEST_DIR/UPGRADE_STATUS.txt"

    echo "- Upgrade source: $PREVIOUS_TAG"
    echo "- Upgrade installation: PASS"
    echo "- Data preservation: PASS"
    echo "- Upgrade test: PASS"
  else
    {
      echo "STATUS=NOT_RUN"
      echo "REASON=NO_PREVIOUS_RELEASE"
      echo "INSTALLATION=NOT_RUN"
      echo "DATA_PRESERVATION=NOT_RUN"
    } > "$TEST_DIR/UPGRADE_STATUS.txt"

    echo "- Previous release: unavailable"
    echo "- Upgrade test: NOT RUN"
  fi
} >> "$GITHUB_STEP_SUMMARY"

UPGRADE_STATUS="$(sed -n 's/^STATUS=//p' "$TEST_DIR/UPGRADE_STATUS.txt")"
echo "=== ANDROID INSTALLATION AND LAUNCH: PASS | UPGRADE: $UPGRADE_STATUS ==="
