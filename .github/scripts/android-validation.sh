#!/usr/bin/env bash
set -Eeuo pipefail

mkdir -p "$TEST_DIR"

{
  echo "STATUS=INCOMPLETE"
  echo "CLASSIFICATION=NOT_RUN"
  echo "INSTALLATION=NOT_CONFIRMED"
  echo "DATA_PRESERVATION=NOT_CONFIRMED"
  echo "ROLLBACK=NOT_CONFIRMED"
} > "$TEST_DIR/UPGRADE_STATUS.txt"

PREVIOUS_TAG=""
OLD_VERSION=""
NEW_VERSION=""
ROLLBACK_STATUS="NOT_RUN"
DATA_STATUS="NOT_RUN"
INSTALL_STATUS="NOT_RUN"

collect_failure() {
  local status=$?
  trap - EXIT

  if [ "$status" -ne 0 ]; then
    {
      echo "STATUS=FAIL"
      echo "CLASSIFICATION=PRODUCT_FAILURE_OR_BLOCKED_PREREQUISITE"
      echo "EXIT_CODE=$status"
      echo "INSTALLATION=$INSTALL_STATUS"
      echo "DATA_PRESERVATION=$DATA_STATUS"
      echo "ROLLBACK=$ROLLBACK_STATUS"
      echo "SOURCE_TAG=${PREVIOUS_TAG:-NOT_RESOLVED}"
      echo "OLD_VERSION_CODE=${OLD_VERSION:-UNKNOWN}"
      echo "NEW_VERSION_CODE=${NEW_VERSION:-UNKNOWN}"
      echo "CAUSE=SEE_FAILURE_DIAGNOSTICS"
    } > "$TEST_DIR/VALIDATION_FAILURE.txt"

    adb logcat -d -b all > "$TEST_DIR/failure-logcat.txt" 2>&1 || true
    adb shell dumpsys package com.monolith > "$TEST_DIR/failure-package-state.txt" 2>&1 || true
    adb shell pm list instrumentation > "$TEST_DIR/failure-instrumentation-list.txt" 2>&1 || true
  fi

  exit "$status"
}
trap collect_failure EXIT

echo "=== MONOLITH INSTALL / UPGRADE / ROLLBACK VALIDATION ==="

adb wait-for-device
BOOT_STATUS="$(adb shell getprop sys.boot_completed | tr -d '\r')"
if [ "$BOOT_STATUS" != "1" ]; then
  echo "::error::ANDROID_EMULATOR_NOT_BOOTED"
  exit 1
fi

ABILIST="$(adb shell getprop ro.product.cpu.abilist | tr -d '\r')"
echo "Emulator ABIs: $ABILIST"

BUILD_TOOLS_VERSION="$(
  find "$ANDROID_SDK_ROOT/build-tools" -mindepth 1 -maxdepth 1 -type d \
    -printf '%f\n' | sort -V | tail -n 1
)"
BUILD_TOOLS="$ANDROID_SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION"
AAPT="$BUILD_TOOLS/aapt"
APKSIGNER="$BUILD_TOOLS/apksigner"

test -x "$AAPT"
test -x "$APKSIGNER"
test -s "$APK_PATH"

"$APKSIGNER" verify "$APK_PATH"
"$AAPT" dump badging "$APK_PATH" > "$TEST_DIR/candidate-metadata.txt"

NEW_VERSION="$(
  sed -n "s/.*versionCode='\\([0-9]*\\)'.*/\\1/p" \
    "$TEST_DIR/candidate-metadata.txt" | head -n 1
)"
NEW_PACKAGE="$(
  sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" \
    "$TEST_DIR/candidate-metadata.txt" | head -n 1
)"

if [ "$NEW_VERSION" != "$EXPECTED_VERSION_CODE" ]; then
  echo "::error::APK_VERSION_CHANGED_AFTER_VALIDATION"
  exit 1
fi
if [ "$NEW_PACKAGE" != "com.monolith" ]; then
  echo "::error::APK_PACKAGE_ID_INVALID"
  exit 1
fi

certificate_sha256() {
  "$APKSIGNER" verify --print-certs "$1" 2>&1 \
    | awk -F': ' '/certificate SHA-256 digest:/ {print $2; exit}' \
    | tr -d ':' | tr '[:upper:]' '[:lower:]'
}

run_upgrade_probe() {
  local mode="$1"
  local output="$TEST_DIR/upgrade-probe-$mode.txt"

  adb shell am instrument -w \
    -e class com.monolith.UpgradeDataProbeTest \
    -e monolith.upgrade.mode "$mode" \
    "$TEST_PACKAGE/androidx.test.runner.AndroidJUnitRunner" \
    | tee "$output"

  grep -Eq 'OK \\(1 test\\)' "$output" || {
    echo "::error::UPGRADE_DATA_PROBE_FAILED: $mode"
    exit 1
  }
}

verify_installed_version() {
  local expected="$1"
  adb shell dumpsys package com.monolith > "$TEST_DIR/installed-package.txt"
  grep -Eq "versionCode=$expected([[:space:]]|$)" "$TEST_DIR/installed-package.txt" || {
    echo "::error::INSTALLED_VERSION_MISMATCH expected=$expected"
    exit 1
  }
}

launch_and_verify() {
  local label="$1"
  adb shell am force-stop com.monolith
  adb shell am start -W -n com.monolith/.SplashActivity \
    | tee "$TEST_DIR/$label-launch.txt"

  sleep 8

  local pid
  pid="$(adb shell pidof com.monolith | tr -d '\r' || true)"
  if [ -z "$pid" ]; then
    echo "::error::APPLICATION_PROCESS_NOT_RUNNING after $label"
    exit 1
  fi

  adb shell dumpsys activity activities > "$TEST_DIR/$label-foreground.txt"
  grep -E 'mResumedActivity|topResumedActivity' "$TEST_DIR/$label-foreground.txt" \
    | grep -q 'com.monolith/' || {
      echo "::error::APPLICATION_NOT_IN_FOREGROUND after $label"
      exit 1
    }
}

if [ "$IS_RELEASE_RUN" = "true" ]; then
  echo "Running instrumentation tests against the actual release variant..."
  gradle --no-daemon --stacktrace connectedReleaseAndroidTest \
    > "$TEST_DIR/android-release-instrumentation.log" 2>&1 || {
      cat "$TEST_DIR/android-release-instrumentation.log"
      echo "::error::ANDROID_RELEASE_INSTRUMENTATION_FAILED"
      exit 1
    }
  cat "$TEST_DIR/android-release-instrumentation.log"

  UPGRADE_TEST_APK="$GITHUB_WORKSPACE/app/build/outputs/apk/androidTest/release/app-release-androidTest.apk"
  if [ ! -s "$UPGRADE_TEST_APK" ]; then
    echo "::error::UPGRADE_TEST_APK_MISSING"
    find "$GITHUB_WORKSPACE/app/build/outputs/apk/androidTest" -type f -print || true
    exit 1
  fi

  RELEASES_JSON="$(gh api "repos/$GITHUB_REPOSITORY/releases?per_page=100")"
  PREVIOUS_RELEASE_INFO="$(
    printf '%s' "$RELEASES_JSON" | python3 -c '
import json, sys
for release in json.load(sys.stdin):
    if release.get("draft") or release.get("prerelease") or not release.get("published_at"):
        continue
    assets = {asset.get("name") for asset in release.get("assets", [])}
    asset = "app-release.apk" if "app-release.apk" in assets else (
        "app-debug.apk" if "app-debug.apk" in assets else None
    )
    if asset:
        print(release.get("tag_name", "") + "\\t" + asset)
        break
'
  )"

  if [ -z "$PREVIOUS_RELEASE_INFO" ]; then
    echo "::error::RELEASE_UPGRADE_BASELINE_MISSING"
    exit 1
  fi

  PREVIOUS_TAG="${PREVIOUS_RELEASE_INFO%%$'\t'*}"
  PREVIOUS_ASSET="${PREVIOUS_RELEASE_INFO#*$'\t'}"
  mkdir -p "$TEST_DIR/previous"

  gh release download "$PREVIOUS_TAG" \
    --repo "$GITHUB_REPOSITORY" \
    --pattern "$PREVIOUS_ASSET" \
    --dir "$TEST_DIR/previous"

  OLD_APK="$TEST_DIR/previous/$PREVIOUS_ASSET"
  test -s "$OLD_APK"
  "$APKSIGNER" verify "$OLD_APK"
  "$AAPT" dump badging "$OLD_APK" > "$TEST_DIR/previous-metadata.txt"

  OLD_PACKAGE="$(
    sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" \
      "$TEST_DIR/previous-metadata.txt" | head -n 1
  )"
  OLD_VERSION="$(
    sed -n "s/.*versionCode='\\([0-9]*\\)'.*/\\1/p" \
      "$TEST_DIR/previous-metadata.txt" | head -n 1
  )"

  if [ "$OLD_PACKAGE" != "com.monolith" ] || [ -z "$OLD_VERSION" ]; then
    echo "::error::PREVIOUS_RELEASE_METADATA_INVALID"
    exit 1
  fi
  if [ "$NEW_VERSION" -le "$OLD_VERSION" ]; then
    echo "::error::UPGRADE_VERSION_CODE_NOT_INCREASING"
    exit 1
  fi

  OLD_CERT="$(certificate_sha256 "$OLD_APK")"
  NEW_CERT="$(certificate_sha256 "$APK_PATH")"
  TEST_CERT="$(certificate_sha256 "$UPGRADE_TEST_APK")"

  if [ -z "$OLD_CERT" ] || [ "$OLD_CERT" != "$NEW_CERT" ] || [ "$TEST_CERT" != "$NEW_CERT" ]; then
    echo "::error::UPGRADE_SIGNING_CERTIFICATE_MISMATCH"
    exit 1
  fi

  "$AAPT" dump badging "$UPGRADE_TEST_APK" > "$TEST_DIR/upgrade-test-metadata.txt"
  TEST_PACKAGE="$(
    sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" \
      "$TEST_DIR/upgrade-test-metadata.txt" | head -n 1
  )"
  if [ -z "$TEST_PACKAGE" ]; then
    echo "::error::UPGRADE_TEST_PACKAGE_UNREADABLE"
    exit 1
  fi

  # Start from a clean emulator state, then install the previous published APK.
  adb uninstall "$TEST_PACKAGE" >/dev/null 2>&1 || true
  adb uninstall com.monolith >/dev/null 2>&1 || true

  echo "Installing previous published release: $PREVIOUS_TAG ($OLD_VERSION)"
  adb install "$OLD_APK" | tee "$TEST_DIR/previous-install.txt"
  INSTALL_STATUS="PREVIOUS_INSTALL_PASS"
  adb install "$UPGRADE_TEST_APK" | tee "$TEST_DIR/upgrade-test-install.txt"
  launch_and_verify "previous"

  echo "Seeding app-private file, SharedPreferences, and SQLite markers on previous version..."
  run_upgrade_probe seed

  echo "Updating previous version to candidate release..."
  adb install -r "$APK_PATH" | tee "$TEST_DIR/update-install.txt"
  verify_installed_version "$NEW_VERSION"
  run_upgrade_probe verify
  DATA_STATUS="UPDATE_DATA_PRESERVATION_PASS"
  INSTALL_STATUS="UPDATE_INSTALL_PASS"

  echo "Rehearsing rollback to the previous signed APK..."
  adb install -r -d "$OLD_APK" | tee "$TEST_DIR/rollback-install.txt"
  verify_installed_version "$OLD_VERSION"
  run_upgrade_probe verify
  ROLLBACK_STATUS="ROLLBACK_AND_DATA_PRESERVATION_PASS"
  launch_and_verify "rollback"

  echo "Re-applying candidate release after rollback rehearsal..."
  adb install -r "$APK_PATH" | tee "$TEST_DIR/reapply-install.txt"
  verify_installed_version "$NEW_VERSION"
  run_upgrade_probe verify
  launch_and_verify "candidate"
  INSTALL_STATUS="FINAL_CANDIDATE_INSTALL_PASS"
else
  echo "Running instrumentation tests against the debug variant..."
  gradle --no-daemon --stacktrace connectedDebugAndroidTest \
    > "$TEST_DIR/android-debug-instrumentation.log" 2>&1 || {
      cat "$TEST_DIR/android-debug-instrumentation.log"
      echo "::error::ANDROID_DEBUG_INSTRUMENTATION_FAILED"
      exit 1
    }
  cat "$TEST_DIR/android-debug-instrumentation.log"

  adb install -r "$APK_PATH" | tee "$TEST_DIR/fresh-install.txt"
  verify_installed_version "$NEW_VERSION"
  launch_and_verify "debug"
  INSTALL_STATUS="DEBUG_INSTALL_AND_LAUNCH_PASS"
  DATA_STATUS="NOT_APPLICABLE_TO_PULL_REQUEST"
  ROLLBACK_STATUS="NOT_APPLICABLE_TO_PULL_REQUEST"
fi

adb logcat -d -b all > "$TEST_DIR/success-logcat.txt"
if grep -Ei 'FATAL EXCEPTION|UnsatisfiedLinkError|dlopen failed|cannot locate symbol' \
  "$TEST_DIR/success-logcat.txt" | tail -n 40 > "$TEST_DIR/native-and-crash-errors.txt"; then
  if [ -s "$TEST_DIR/native-and-crash-errors.txt" ]; then
    echo "::error::APPLICATION_STARTUP_OR_NATIVE_LIBRARY_ERROR"
    cat "$TEST_DIR/native-and-crash-errors.txt"
    exit 1
  fi
fi

{
  echo "STATUS=PASS"
  echo "CLASSIFICATION=PASS"
  echo "SOURCE_TAG=${PREVIOUS_TAG:-NOT_APPLICABLE}"
  echo "OLD_VERSION_CODE=${OLD_VERSION:-NOT_APPLICABLE}"
  echo "NEW_VERSION_CODE=$NEW_VERSION"
  echo "INSTALLATION=$INSTALL_STATUS"
  echo "DATA_PRESERVATION=$DATA_STATUS"
  echo "ROLLBACK=$ROLLBACK_STATUS"
  echo "APK_SHA256=$(sha256sum "$APK_PATH" | awk '{print $1}')"
  echo "UTC=$(date -u +%FT%TZ)"
} > "$TEST_DIR/UPGRADE_STATUS.txt"

python3 - "$TEST_DIR/UPGRADE_STATUS.txt" "$TEST_DIR/upgrade-recovery-report.json" <<'PY'
import json
import sys
from pathlib import Path

source = Path(sys.argv[1])
target = Path(sys.argv[2])
values = {}
for line in source.read_text(encoding="utf-8").splitlines():
    if "=" in line:
        key, value = line.split("=", 1)
        values[key] = value
target.write_text(json.dumps(values, indent=2, sort_keys=True) + "\\n", encoding="utf-8")
PY

{
  echo "# MONOLITH Upgrade and Recovery Evidence"
  echo
  echo "- Status: PASS"
  echo "- Previous release: ${PREVIOUS_TAG:-not applicable}"
  echo "- Previous versionCode: ${OLD_VERSION:-not applicable}"
  echo "- Candidate versionCode: $NEW_VERSION"
  echo "- Update data preservation: $DATA_STATUS"
  echo "- Rollback and data preservation: $ROLLBACK_STATUS"
  echo "- Candidate re-application: $INSTALL_STATUS"
  echo "- APK SHA-256: $(sha256sum "$APK_PATH" | awk '{print $1}')"
} > "$TEST_DIR/upgrade-recovery-report.md"

echo "=== MONOLITH VALIDATION PASS | UPDATE=$DATA_STATUS | ROLLBACK=$ROLLBACK_STATUS ==="
