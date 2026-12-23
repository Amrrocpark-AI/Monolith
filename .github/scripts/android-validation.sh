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
    adb logcat -d -b all > "$TEST_DIR/failure-logcat.txt" 2>&1 || true
    adb shell dumpsys package com.monolith > "$TEST_DIR/failure-package-state.txt" 2>&1 || true
    adb shell getprop > "$TEST_DIR/failure-device-properties.txt" 2>&1 || true
    echo "Failure evidence captured."
  fi

  exit "$STATUS"
}
trap collect_failure EXIT

echo "=== MONOLITH ANDROID VALIDATION ==="

# Instrumentation is always a validation-only Debug build. It must never
# inherit the production APK's run-number identity from the workflow.
echo "Running MONOLITH database instrumentation tests..."
if MONOLITH_VERSION_CODE=1 MONOLITH_VERSION_NAME=MONOLITH-VALIDATION \
  gradle --no-daemon --stacktrace connectedDebugAndroidTest \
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

adb wait-for-device
BOOT_STATUS="$(adb shell getprop sys.boot_completed | tr -d '\r')"
if [ "$BOOT_STATUS" != "1" ]; then
  echo "::error::ANDROID_EMULATOR_NOT_BOOTED"
  exit 1
fi

ABILIST="$(adb shell getprop ro.product.cpu.abilist | tr -d '\r')"
echo "Emulator ABI list: $ABILIST"
# API 35 x86_64 may run ARM64-only applications through ABI translation.
# Installation and launch are the acceptance tests; do not require arm64 in
# the emulator's reported ABI list.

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

NEW_PACKAGE="$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" "$TEST_DIR/candidate-metadata.txt" | head -n 1)"
NEW_VERSION="$(sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" "$TEST_DIR/candidate-metadata.txt" | head -n 1)"
NEW_VERSION_NAME="$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" "$TEST_DIR/candidate-metadata.txt" | head -n 1)"

if [ "$NEW_PACKAGE" != "com.monolith" ] ||
   [ "$NEW_VERSION" != "$EXPECTED_VERSION_CODE" ] ||
   [ "$NEW_VERSION_NAME" != "$EXPECTED_VERSION_NAME" ]; then
  echo "::error::CANDIDATE_APK_IDENTITY_MISMATCH"
  echo "Package: $NEW_PACKAGE"
  echo "Version: $NEW_VERSION_NAME ($NEW_VERSION)"
  echo "Expected: $EXPECTED_VERSION_NAME ($EXPECTED_VERSION_CODE)"
  exit 1
fi

validate_version_transition() {
  local candidate="$1"
  local predecessor="$2"
  [[ "$candidate" =~ ^[0-9]+$ ]] &&
    [[ "$predecessor" =~ ^[0-9]+$ ]] &&
    [ "$candidate" -gt "$predecessor" ]
}

EXPECTED_CERT_SHA256="c46d266242d68dc12282d05f0d5242291b809e2a997d3507665926348fbb9cf6"
NEW_CERT="$(
  "$APKSIGNER" verify --print-certs "$APK_PATH" 2>&1 |
    awk -F': ' '/certificate SHA-256 digest:/ {print $2; exit}' |
    tr -d ':' | tr '[:upper:]' '[:lower:]'
)"

UPGRADE_CASES_FILE="$TEST_DIR/upgrade-cases.tsv"
: > "$UPGRADE_CASES_FILE"
UPGRADE_CASE_COUNT=0

if [ "$IS_RELEASE_RUN" = "true" ]; then
  if [ "$NEW_CERT" != "$EXPECTED_CERT_SHA256" ]; then
    echo "::error::PRODUCTION_SIGNING_CERTIFICATE_MISMATCH"
    echo "Expected: $EXPECTED_CERT_SHA256"
    echo "Actual:   $NEW_CERT"
    exit 1
  fi

  echo "Resolving prior production APKs from GitHub Actions artifacts..."
  WORKFLOW_ID="402906766"
  RUNS_JSON="$TEST_DIR/previous-production-runs.json"

  gh api --paginate --slurp \
    "repos/$GITHUB_REPOSITORY/actions/workflows/$WORKFLOW_ID/runs?branch=main&event=push&status=completed&per_page=100" \
    > "$RUNS_JSON"

  resolve_predecessor() {
    local order="$1"
    local run_id run_number run_attempt run_sha
    local artifacts_json artifact_name destination old_apk old_meta
    local old_package old_version old_cert old_sha

    while IFS=$'\t' read -r run_id run_number run_attempt run_sha; do
      [ -n "$run_id" ] || continue

      artifacts_json="$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$run_id/artifacts?per_page=100")"
      artifact_name="$(
        printf '%s' "$artifacts_json" |
          jq -r --arg prefix "monolith-validation-$run_id-" \
            '[.artifacts[] | select(.expired == false) | select(.name | startswith($prefix))] |
             sort_by(.created_at) | reverse | .[0].name // empty'
      )"

      if [ -z "$artifact_name" ]; then
        echo "Skipping run #$run_number: no unexpired validation artifact."
        continue
      fi

      destination="$TEST_DIR/predecessors/$order-$run_id"
      mkdir -p "$destination"

      if ! gh run download "$run_id" --repo "$GITHUB_REPOSITORY" \
        --name "$artifact_name" --dir "$destination" \
        > "$destination/download.log" 2>&1; then
        echo "Skipping run #$run_number: artifact download failed."
        cat "$destination/download.log"
        rm -rf "$destination"
        continue
      fi

      old_apk="$destination/app-release.apk"
      if [ ! -s "$old_apk" ] || [ ! -s "$destination/SHA256SUMS.txt" ]; then
        echo "Skipping run #$run_number: no complete production APK/checksum pair."
        rm -rf "$destination"
        continue
      fi

      if ! (cd "$destination" && sha256sum --check --status SHA256SUMS.txt); then
        echo "::warning::PREDECESSOR_ARTIFACT_CHECKSUM_INVALID run=$run_number"
        rm -rf "$destination"
        continue
      fi

      if ! "$APKSIGNER" verify "$old_apk" >/dev/null 2>&1; then
        echo "::warning::PREDECESSOR_APK_SIGNATURE_INVALID run=$run_number"
        rm -rf "$destination"
        continue
      fi

      old_meta="$destination/actual-apk-metadata.txt"
      "$AAPT" dump badging "$old_apk" > "$old_meta"
      old_package="$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" "$old_meta" | head -n 1)"
      old_version="$(sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" "$old_meta" | head -n 1)"
      old_cert="$(
        "$APKSIGNER" verify --print-certs "$old_apk" 2>&1 |
          awk -F': ' '/certificate SHA-256 digest:/ {print $2; exit}' |
          tr -d ':' | tr '[:upper:]' '[:lower:]'
      )"
      old_sha="$(sha256sum "$old_apk" | awk '{print $1}')"

      if [ "$old_package" != "com.monolith" ] ||
         [ "$old_version" != "$run_number" ] ||
         ! validate_version_transition "$NEW_VERSION" "$old_version" ||
         [ "$old_cert" != "$EXPECTED_CERT_SHA256" ] ||
         ! grep -q "^sdkVersion:'26'$" "$old_meta" ||
         ! grep -q "^targetSdkVersion:'34'$" "$old_meta" ||
         ! grep -q "^native-code:.*'arm64-v8a'" "$old_meta"; then
        echo "::warning::PREDECESSOR_APK_IDENTITY_INVALID run=$run_number"
        echo "package=$old_package versionCode=$old_version signer=$old_cert"
        rm -rf "$destination"
        continue
      fi

      SELECTED_RUN_ID="$run_id"
      SELECTED_RUN_NUMBER="$run_number"
      SELECTED_RUN_ATTEMPT="$run_attempt"
      SELECTED_RUN_SHA="$run_sha"
      SELECTED_APK="$old_apk"
      SELECTED_APK_SHA="$old_sha"
      echo "Selected $order predecessor: run #$run_number ($run_id), commit $run_sha, APK SHA-256 $old_sha"
      return 0
    done < <(
      jq -r --argjson candidate "$NEW_VERSION" --arg order "$order" '
        [ .[].workflow_runs[] |
          select(.event == "push" and .head_branch == "main" and .run_number < $candidate) |
          [.id, .run_number, .run_attempt, .head_sha] ] |
        sort_by(.[1]) |
        (if $order == "newest" then reverse else . end)[] |
        @tsv
      ' "$RUNS_JSON"
    )

    return 1
  }

  if ! resolve_predecessor oldest; then
    echo "::error::NO_VALID_OLDER_PRODUCTION_APK_ARTIFACT"
    echo "No retained main-branch production artifact passed package, version, checksum and signing validation."
    exit 1
  fi

  OLDEST_RUN_ID="$SELECTED_RUN_ID"
  OLDEST_RUN_NUMBER="$SELECTED_RUN_NUMBER"
  OLDEST_APK="$SELECTED_APK"
  OLDEST_SHA="$SELECTED_APK_SHA"
  printf '%s\t%s\t%s\t%s\n' "$OLDEST_RUN_ID" "$OLDEST_RUN_NUMBER" "$OLDEST_APK" "$OLDEST_SHA" \
    >> "$UPGRADE_CASES_FILE"

  if resolve_predecessor newest; then
    if [ "$SELECTED_RUN_ID" != "$OLDEST_RUN_ID" ]; then
      printf '%s\t%s\t%s\t%s\n' "$SELECTED_RUN_ID" "$SELECTED_RUN_NUMBER" "$SELECTED_APK" "$SELECTED_APK_SHA" \
        >> "$UPGRADE_CASES_FILE"
    else
      echo "Only one valid retained production predecessor exists; it will be tested once."
    fi
  else
    echo "::error::NEWEST_VALID_PRODUCTION_PREDECESSOR_NOT_RESOLVED"
    exit 1
  fi

  # Production APKs are non-debuggable. Use the disposable emulator's root
  # adbd only to seed a private test marker; the APK and manifest stay unchanged.
  if ! adb root > "$TEST_DIR/adb-root.txt" 2>&1; then
    cat "$TEST_DIR/adb-root.txt"
    echo "::error::EMULATOR_ROOT_REQUIRED_FOR_RELEASE_DATA_PRESERVATION"
    exit 1
  fi
  adb wait-for-device
  EMULATOR_UID="$(adb shell id -u | tr -d '\r')"
  if [ "$EMULATOR_UID" != "0" ]; then
    echo "::error::EMULATOR_ADBD_DID_NOT_ENTER_ROOT_MODE"
    exit 1
  fi

  while IFS=$'\t' read -r predecessor_run predecessor_version predecessor_apk predecessor_sha; do
    [ -n "$predecessor_apk" ] || continue
    UPGRADE_CASE_COUNT=$((UPGRADE_CASE_COUNT + 1))
    case_dir="$TEST_DIR/upgrade-case-$UPGRADE_CASE_COUNT"
    mkdir -p "$case_dir"

    echo "=== DIRECT UPGRADE CASE $UPGRADE_CASE_COUNT: run #$predecessor_version ==="
    adb uninstall com.monolith >/dev/null 2>&1 || true
    adb install "$predecessor_apk" | tee "$case_dir/predecessor-install.txt"
    adb shell am force-stop com.monolith
    adb shell am start -W -n com.monolith/.SplashActivity | tee "$case_dir/predecessor-launch.txt"

    sleep 5
    predecessor_pid="$(adb shell pidof com.monolith | tr -d '\r' || true)"
    if [ -z "$predecessor_pid" ]; then
      echo "::error::PREDECESSOR_APPLICATION_DID_NOT_START run=$predecessor_version"
      exit 1
    fi

    app_uid="$(adb shell stat -c '%u' /data/user/0/com.monolith | tr -d '\r')"
    if ! [[ "$app_uid" =~ ^[0-9]+$ ]]; then
      echo "::error::PREDECESSOR_APP_UID_UNREADABLE run=$predecessor_version"
      exit 1
    fi

    marker_path="/data/user/0/com.monolith/files/ci-upgrade-test/case-$UPGRADE_CASE_COUNT"
    adb shell mkdir -p /data/user/0/com.monolith/files/ci-upgrade-test
    printf 'MONOLITH_UPGRADE_OK:%s' "$predecessor_run" > "$case_dir/data-marker.txt"
    adb push "$case_dir/data-marker.txt" "$marker_path" > "$case_dir/marker-create.txt"
    adb shell chown "$app_uid:$app_uid" "$marker_path"
    adb shell chmod 600 "$marker_path"
    adb shell test -s "$marker_path" || {
      echo "::error::UPGRADE_MARKER_CREATION_FAILED run=$predecessor_version"
      exit 1
    }

    if ! adb install -r "$APK_PATH" > "$case_dir/update-install.txt" 2>&1; then
      cat "$case_dir/update-install.txt"
      echo "::error::IN_PLACE_UPGRADE_INSTALL_FAILED run=$predecessor_version"
      exit 1
    fi
    cat "$case_dir/update-install.txt"

    preserved_marker="$(adb shell cat "$marker_path" | tr -d '\r')"
    if [ "$preserved_marker" != "MONOLITH_UPGRADE_OK:$predecessor_run" ]; then
      echo "::error::UPGRADE_DATA_PRESERVATION_FAILED run=$predecessor_version"
      exit 1
    fi

    installed_version="$(
      adb shell dumpsys package com.monolith |
        sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -n 1
    )"
    if [ "$installed_version" != "$NEW_VERSION" ]; then
      echo "::error::UPGRADE_INSTALLED_VERSION_MISMATCH run=$predecessor_version"
      exit 1
    fi

    {
      echo "PREDECESSOR_RUN_ID=$predecessor_run"
      echo "PREDECESSOR_VERSION_CODE=$predecessor_version"
      echo "PREDECESSOR_APK_SHA256=$predecessor_sha"
      echo "CANDIDATE_VERSION_CODE=$NEW_VERSION"
      echo "CANDIDATE_APK_SHA256=$(sha256sum "$APK_PATH" | awk '{print $1}')"
      echo "IN_PLACE_INSTALL=PASS"
      echo "DATA_MARKER_PRESERVATION=PASS"
    } > "$case_dir/UPGRADE_EVIDENCE.txt"
  done < "$UPGRADE_CASES_FILE"
else
  echo "Non-production validation run: clean-install and launch only."
  adb install "$APK_PATH" | tee "$TEST_DIR/fresh-install.txt"
fi

echo "Verifying installed package..."
adb shell pm path com.monolith | grep -q '^package:' || {
  echo "::error::PACKAGE_NOT_INSTALLED"
  exit 1
}

adb shell dumpsys package com.monolith > "$TEST_DIR/installed-package.txt"
installed_version="$(
  sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' "$TEST_DIR/installed-package.txt" | head -n 1
)"
if [ "$installed_version" != "$NEW_VERSION" ]; then
  echo "::error::INSTALLED_VERSION_MISMATCH"
  exit 1
fi

echo "Launching candidate application..."
adb shell am force-stop com.monolith
adb shell am start -W -n com.monolith/.SplashActivity | tee "$TEST_DIR/candidate-launch.txt"
sleep 10

PID="$(adb shell pidof com.monolith | tr -d '\r' || true)"
if [ -z "$PID" ]; then
  echo "::error::APPLICATION_PROCESS_NOT_RUNNING"
  exit 1
fi

adb shell dumpsys activity activities > "$TEST_DIR/foreground-activity.txt"
if ! grep -E 'mResumedActivity|topResumedActivity' "$TEST_DIR/foreground-activity.txt" |
  grep -q 'com.monolith/'; then
  echo "::error::APPLICATION_NOT_IN_FOREGROUND"
  cat "$TEST_DIR/foreground-activity.txt"
  exit 1
fi

adb logcat -d -b all --pid="$PID" > "$TEST_DIR/success-logcat.txt"
if grep -Ei "FATAL EXCEPTION|UnsatisfiedLinkError|dlopen failed|cannot locate symbol" \
  "$TEST_DIR/success-logcat.txt" | tail -n 40 > "$TEST_DIR/native-and-crash-errors.txt"; then
  if [ -s "$TEST_DIR/native-and-crash-errors.txt" ]; then
    echo "::error::APPLICATION_STARTUP_OR_NATIVE_LIBRARY_ERROR"
    cat "$TEST_DIR/native-and-crash-errors.txt"
    exit 1
  fi
fi

if [ "$IS_RELEASE_RUN" = "true" ]; then
  {
    echo "STATUS=PASS"
    echo "UPGRADE_CASE_COUNT=$UPGRADE_CASE_COUNT"
    echo "PREDECESSOR_RUNS=$(cut -f1 "$UPGRADE_CASES_FILE" | paste -sd ';' -)"
    echo "PREDECESSOR_VERSION_CODES=$(cut -f2 "$UPGRADE_CASES_FILE" | paste -sd ';' -)"
    echo "INSTALLATION=PASS"
    echo "DATA_PRESERVATION=PASS"
  } > "$TEST_DIR/UPGRADE_STATUS.txt"

  {
    echo "## Android installation and launch: PASS"
    echo "- API level: 35"
    echo "- Emulator architecture: x86_64"
    echo "- Emulator reported ABIs: $ABILIST"
    echo "- Candidate native ABI: arm64-v8a"
    echo "- Installed version: $NEW_VERSION"
    echo "- Direct production upgrade cases: $UPGRADE_CASE_COUNT"
    echo "- In-place installation: PASS"
    echo "- Data marker preservation: PASS"
    echo "- Upgrade test: PASS"
  } >> "$GITHUB_STEP_SUMMARY"
else
  {
    echo "STATUS=NOT_APPLICABLE"
    echo "REASON=NON_PRODUCTION_PULL_REQUEST_VALIDATION"
    echo "INSTALLATION=PASS"
    echo "DATA_PRESERVATION=NOT_TESTED"
  } > "$TEST_DIR/UPGRADE_STATUS.txt"

  {
    echo "## Android clean installation and launch: PASS"
    echo "- Validation-only Debug APK"
    echo "- Production upgrade validation: runs only on main pushes"
  } >> "$GITHUB_STEP_SUMMARY"
fi

UPGRADE_STATUS="$(sed -n 's/^STATUS=//p' "$TEST_DIR/UPGRADE_STATUS.txt")"
echo "=== ANDROID VALIDATION: PASS | UPGRADE: $UPGRADE_STATUS ==="
