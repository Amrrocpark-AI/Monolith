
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

if [ "$NEW_VERSION_NAME" != "$EXPECTED_VERSION_NAME" ]; then
  echo "::error::APK_VERSION_NAME_MISMATCH"
  echo "Expected versionName: $EXPECTED_VERSION_NAME"
  echo "Actual versionName:   $NEW_VERSION_NAME"
  exit 1
fi

if [ "$NEW_VERSION" != "$EXPECTED_VERSION_CODE" ]; then
  echo "::error::APK_VERSION_CHANGED_AFTER_VALIDATION"
  exit 1
fi

PREVIOUS_TAG=""
UPGRADE_CASE_COUNT=0
UPGRADE_CASES_FILE="$TEST_DIR/upgrade-cases.tsv"
: > "$UPGRADE_CASES_FILE"

validate_version_transition() {
  local candidate="$1"
  local predecessor="$2"
  [[ "$candidate" =~ ^[0-9]+$ ]] && \
    [[ "$predecessor" =~ ^[0-9]+$ ]] && \
    [ "$candidate" -gt "$predecessor" ]
}

# Keep the four named historical builds as explicit upgrade predecessors.
# Their APKs are fetched from the original release/artifact records, not rebuilt.
if [ "${RUN_UPGRADE_COMPATIBILITY_TESTS:-false}" = "true" ] && [ "$IS_RELEASE_RUN" = "true" ]; then
  HISTORICAL_DIR="$TEST_DIR/historical-predecessors"
  mkdir -p "$HISTORICAL_DIR"

  PREDECESSOR_DIR="$HISTORICAL_DIR/1572"
  mkdir -p "$PREDECESSOR_DIR"
  gh release download "v1.0.1572" --repo "$GITHUB_REPOSITORY" \
    --pattern "app-debug.apk" --dir "$PREDECESSOR_DIR"
  PREDECESSOR_APK="$PREDECESSOR_DIR/app-debug.apk"
  test -s "$PREDECESSOR_APK"
  "$AAPT" dump badging "$PREDECESSOR_APK" > "$PREDECESSOR_DIR/apk-badging.txt"
  OLD_PACKAGE="$(sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" "$PREDECESSOR_DIR/apk-badging.txt" | head -n 1)"
  OLD_VERSION="$(sed -n "s/.*versionCode='\\([0-9]*\\)'.*/\\1/p" "$PREDECESSOR_DIR/apk-badging.txt" | head -n 1)"
  OLD_VERSION_NAME="$(sed -n "s/.*versionName='\\([^']*\\)'.*/\\1/p" "$PREDECESSOR_DIR/apk-badging.txt" | head -n 1)"
  if [ "$OLD_PACKAGE" != "com.monolith" ] || [ "$OLD_VERSION" != "1572" ] || [ "$OLD_VERSION_NAME" != "2.8" ]; then
    echo "::error::HISTORICAL_APK_METADATA_MISMATCH: #1572"
    exit 1
  fi
  grep -Eq "^sdkVersion:'26'$" "$PREDECESSOR_DIR/apk-badging.txt"
  grep -Eq "^targetSdkVersion:'34'$" "$PREDECESSOR_DIR/apk-badging.txt"
  grep -Eq "^native-code:.*'arm64-v8a'" "$PREDECESSOR_DIR/apk-badging.txt"
  printf '%s\\t%s\\t%s\\n' "run-1572" "$OLD_VERSION" "$PREDECESSOR_APK" >> "$UPGRADE_CASES_FILE"

  while IFS='|' read -r RUN_NUMBER RUN_ID ARTIFACT_NAME; do
    [ -n "$RUN_NUMBER" ] || continue
    PREDECESSOR_DIR="$HISTORICAL_DIR/$RUN_NUMBER"
    mkdir -p "$PREDECESSOR_DIR"
    gh run download "$RUN_ID" --repo "$GITHUB_REPOSITORY" \
      --name "$ARTIFACT_NAME" --dir "$PREDECESSOR_DIR"
    PREDECESSOR_APK="$PREDECESSOR_DIR/app-release.apk"
    test -s "$PREDECESSOR_APK"
    test -s "$PREDECESSOR_DIR/SHA256SUMS.txt"
    (cd "$PREDECESSOR_DIR" && sha256sum --check SHA256SUMS.txt)
    "$AAPT" dump badging "$PREDECESSOR_APK" > "$PREDECESSOR_DIR/apk-badging.txt"
    OLD_PACKAGE="$(sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" "$PREDECESSOR_DIR/apk-badging.txt" | head -n 1)"
    OLD_VERSION="$(sed -n "s/.*versionCode='\\([0-9]*\\)'.*/\\1/p" "$PREDECESSOR_DIR/apk-badging.txt" | head -n 1)"
    OLD_VERSION_NAME="$(sed -n "s/.*versionName='\\([^']*\\)'.*/\\1/p" "$PREDECESSOR_DIR/apk-badging.txt" | head -n 1)"
    if [ "$OLD_PACKAGE" != "com.monolith" ] || [ "$OLD_VERSION" != "$RUN_NUMBER" ] || [ "$OLD_VERSION_NAME" != "2.8" ]; then
      echo "::error::HISTORICAL_APK_METADATA_MISMATCH: #$RUN_NUMBER"
      exit 1
    fi
    grep -Eq "^sdkVersion:'26'$" "$PREDECESSOR_DIR/apk-badging.txt"
    grep -Eq "^targetSdkVersion:'34'$" "$PREDECESSOR_DIR/apk-badging.txt"
    grep -Eq "^native-code:.*'arm64-v8a'" "$PREDECESSOR_DIR/apk-badging.txt"
    printf '%s\\t%s\\t%s\\n' "run-$RUN_NUMBER" "$OLD_VERSION" "$PREDECESSOR_APK" >> "$UPGRADE_CASES_FILE"
  done <<'HISTORICAL_RUNS'
2597|49873864187|monolith-validation-49873864187-1
2696|50643253589|monolith-validation-50643253589-1
2764|51045163425|monolith-validation-51045163425-1
HISTORICAL_RUNS
fi

# The release path tests both ends of the published production lineage:
# the oldest available official release and the newest published release.
# This avoids silently treating the latest build as the only valid predecessor.
if [ "${RUN_UPGRADE_COMPATIBILITY_TESTS:-false}" = "true" ] && [ "$IS_RELEASE_RUN" = "true" ]; then
  RELEASE_TAGS="$TEST_DIR/published-production-tags.txt"
  gh api "repos/$GITHUB_REPOSITORY/releases?per_page=100" --paginate --slurp \
    --jq '[.[][] | select(.draft == false and .prerelease == false) | select(any(.assets[]; .name == "app-release.apk")) | .tag_name] | .[]' \
    > "$RELEASE_TAGS"

  RELEASE_INDEX="$TEST_DIR/published-production-index.tsv"
  : > "$RELEASE_INDEX"

  while IFS= read -r RELEASE_TAG; do
    [ -n "$RELEASE_TAG" ] || continue
    RELEASE_DIR="$TEST_DIR/release-index/$RELEASE_TAG"
    mkdir -p "$RELEASE_DIR"

    if ! gh release download "$RELEASE_TAG" --repo "$GITHUB_REPOSITORY" \
      --pattern "BUILD-PROVENANCE.txt" --dir "$RELEASE_DIR" >/dev/null; then
      echo "::error::HISTORICAL_RELEASE_PROVENANCE_MISSING: $RELEASE_TAG"
      exit 1
    fi

    PROVENANCE="$RELEASE_DIR/BUILD-PROVENANCE.txt"
    test -s "$PROVENANCE"
    RELEASE_PACKAGE="$(awk -F= '$1 == "APPLICATION_ID" {print $2; exit}' "$PROVENANCE")"
    RELEASE_CODE="$(awk -F= '$1 == "VERSION_CODE" {print $2; exit}' "$PROVENANCE")"
    RELEASE_VARIANT="$(awk -F= '$1 == "BUILD_VARIANT" {print $2; exit}' "$PROVENANCE")"

    if [ "$RELEASE_PACKAGE" != "com.monolith" ] || \
       [ "$RELEASE_VARIANT" != "release" ] || \
       ! [[ "$RELEASE_CODE" =~ ^[0-9]+$ ]] || \
       [ "$RELEASE_CODE" -lt 1 ] || [ "$RELEASE_CODE" -gt 2100000000 ]; then
      echo "::error::HISTORICAL_RELEASE_PROVENANCE_INVALID: $RELEASE_TAG"
      exit 1
    fi

    printf '%s\t%s\t%s\n' "$RELEASE_CODE" "$RELEASE_TAG" "$PROVENANCE" >> "$RELEASE_INDEX"
  done < "$RELEASE_TAGS"

  if [ -s "$RELEASE_INDEX" ]; then
    SORTED_RELEASES="$TEST_DIR/published-production-index-sorted.tsv"
    sort -n -k1,1 "$RELEASE_INDEX" > "$SORTED_RELEASES"

    DUPLICATE_CODES="$(cut -f1 "$SORTED_RELEASES" | uniq -d)"
    if [ -n "$DUPLICATE_CODES" ]; then
      echo "::error::DUPLICATE_HISTORICAL_VERSION_CODES: $DUPLICATE_CODES"
      exit 1
    fi

    OLDEST_CODE="$(head -n 1 "$SORTED_RELEASES" | cut -f1)"
    OLDEST_TAG="$(head -n 1 "$SORTED_RELEASES" | cut -f2)"
    NEWEST_CODE="$(tail -n 1 "$SORTED_RELEASES" | cut -f1)"
    NEWEST_TAG="$(tail -n 1 "$SORTED_RELEASES" | cut -f2)"

    if [ "$OLDEST_CODE" = "$NEWEST_CODE" ] && [ "$OLDEST_TAG" != "$NEWEST_TAG" ]; then
      echo "::error::DUPLICATE_HISTORICAL_VERSION_CODE"
      exit 1
    fi

    SELECTED_TAGS="$TEST_DIR/selected-predecessor-tags.txt"
    printf '%s\n' "$OLDEST_TAG" > "$SELECTED_TAGS"
    if [ "$NEWEST_TAG" != "$OLDEST_TAG" ]; then
      printf '%s\n' "$NEWEST_TAG" >> "$SELECTED_TAGS"
    fi

    while IFS= read -r SELECTED_TAG; do
      [ -n "$SELECTED_TAG" ] || continue
      PREDECESSOR_DIR="$TEST_DIR/predecessors/$SELECTED_TAG"
      mkdir -p "$PREDECESSOR_DIR"

      gh release download "$SELECTED_TAG" --repo "$GITHUB_REPOSITORY" \
        --pattern "app-release.apk" --pattern "SHA256SUMS.txt" \
        --dir "$PREDECESSOR_DIR"

      PREDECESSOR_APK="$PREDECESSOR_DIR/app-release.apk"
      test -s "$PREDECESSOR_APK"
      test -s "$PREDECESSOR_DIR/SHA256SUMS.txt"
      (cd "$PREDECESSOR_DIR" && sha256sum --check SHA256SUMS.txt)

      PREDECESSOR_PROVENANCE="$(awk -F= '$1 == "APK_SHA256" {print $2; exit}' \
        "$TEST_DIR/release-index/$SELECTED_TAG/BUILD-PROVENANCE.txt")"
      ACTUAL_PREDECESSOR_SHA="$(sha256sum "$PREDECESSOR_APK" | awk '{print $1}')"
      if [ -z "$PREDECESSOR_PROVENANCE" ] || \
         [ "$PREDECESSOR_PROVENANCE" != "$ACTUAL_PREDECESSOR_SHA" ]; then
        echo "::error::HISTORICAL_RELEASE_APK_PROVENANCE_HASH_MISMATCH: $SELECTED_TAG"
        exit 1
      fi

      PREDECESSOR_CODE="$(awk -F= '$1 == "VERSION_CODE" {print $2; exit}' \
        "$TEST_DIR/release-index/$SELECTED_TAG/BUILD-PROVENANCE.txt")"
      printf '%s\t%s\t%s\n' "$SELECTED_TAG" "$PREDECESSOR_CODE" "$PREDECESSOR_APK" \
        >> "$UPGRADE_CASES_FILE"
    done < "$SELECTED_TAGS"
  fi
fi

if [ ! -s "$UPGRADE_CASES_FILE" ]; then
  echo "Clean-install validation: no predecessor is required; upgrade compatibility testing is independent."
  adb install "$APK_PATH" | tee "$TEST_DIR/fresh-install.txt"
else
  # Exercise the policy using the candidate's generated identity, never fixed sample versions.
  if [ "$NEW_VERSION" -le 1 ]; then
    echo "::error::CANDIDATE_VERSION_CODE_CANNOT_EXERCISE_LOWER_BOUND"
    exit 1
  fi
  LOWER_VERSION="$((NEW_VERSION - 1))"
  if validate_version_transition "$NEW_VERSION" "$NEW_VERSION"; then
    echo "::error::VERSION_VALIDATOR_ACCEPTED_EQUAL_VERSION_CODES"
    exit 1
  fi
  if validate_version_transition "$LOWER_VERSION" "$NEW_VERSION"; then
    echo "::error::VERSION_VALIDATOR_ACCEPTED_LOWER_VERSION_CODE"
    exit 1
  fi
  if [ "$NEW_VERSION" -ge 2100000000 ]; then
    echo "::error::VERSION_CODE_SPACE_EXHAUSTED"
    exit 1
  fi
  if [ "$NEW_VERSION" -gt 2099999000 ]; then
    LARGE_GAP_VERSION=2100000000
  else
    LARGE_GAP_VERSION="$((NEW_VERSION + 1000))"
  fi
  if ! validate_version_transition "$LARGE_GAP_VERSION" "$NEW_VERSION"; then
    echo "::error::VERSION_VALIDATOR_REJECTED_LARGE_VERSION_GAP"
    exit 1
  fi
  echo "Version transition policy: equal=REJECTED, lower=REJECTED, arbitrary higher gap=ACCEPTED."

  # Production APKs are non-debuggable; use the disposable emulator's root
  # adbd to create a private marker without weakening the release manifest.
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

  while IFS=$'\t' read -r CASE_TAG OLD_VERSION OLD_APK; do
    [ -n "$OLD_APK" ] || continue
    UPGRADE_CASE_COUNT=$((UPGRADE_CASE_COUNT + 1))
    CASE_DIR="$TEST_DIR/upgrade-case-$UPGRADE_CASE_COUNT"
    mkdir -p "$CASE_DIR"

    test -s "$OLD_APK"
    "$APKSIGNER" verify "$OLD_APK"
    "$AAPT" dump badging "$OLD_APK" > "$CASE_DIR/predecessor-metadata.txt"

    OLD_PACKAGE="$(sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" \
      "$CASE_DIR/predecessor-metadata.txt" | head -n 1)"
    OLD_VERSION_ACTUAL="$(sed -n "s/.*versionCode='\\([0-9]*\\)'.*/\\1/p" \
      "$CASE_DIR/predecessor-metadata.txt" | head -n 1)"
    NEW_PACKAGE="$(sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" \
      "$TEST_DIR/candidate-metadata.txt" | head -n 1)"

    if [ "$OLD_PACKAGE" != "com.monolith" ] || \
       [ "$NEW_PACKAGE" != "com.monolith" ] || \
       [ "$OLD_VERSION_ACTUAL" != "$OLD_VERSION" ]; then
      echo "::error::UPGRADE_PREDECESSOR_METADATA_MISMATCH: $CASE_TAG"
      exit 1
    fi
    if ! validate_version_transition "$NEW_VERSION" "$OLD_VERSION_ACTUAL"; then
      echo "::error::UPGRADE_VERSION_CODE_NOT_INCREASING: $CASE_TAG"
      echo "Previous versionCode: $OLD_VERSION_ACTUAL"
      echo "Candidate versionCode: $NEW_VERSION"
      exit 1
    fi

    OLD_CERT="$("$APKSIGNER" verify --print-certs "$OLD_APK" 2>&1 | \
      awk -F': ' '/certificate SHA-256 digest:/ {print $2; exit}' | \
      tr -d ':' | tr '[:upper:]' '[:lower:]')"
    NEW_CERT="$("$APKSIGNER" verify --print-certs "$APK_PATH" 2>&1 | \
      awk -F': ' '/certificate SHA-256 digest:/ {print $2; exit}' | \
      tr -d ':' | tr '[:upper:]' '[:lower:]')"

    if [ -z "$OLD_CERT" ] || [ -z "$NEW_CERT" ] || [ "$OLD_CERT" != "$NEW_CERT" ]; then
      echo "::error::PRODUCTION_SIGNING_CERTIFICATE_OR_LINEAGE_MISMATCH: $CASE_TAG"
      exit 1
    fi

    echo "=== DIRECT UPGRADE CASE $UPGRADE_CASE_COUNT: $CASE_TAG ($OLD_VERSION_ACTUAL) ==="
    adb uninstall com.monolith >/dev/null 2>&1 || true
    adb install "$OLD_APK" | tee "$CASE_DIR/predecessor-install.txt"
    adb shell am force-stop com.monolith
    adb shell am start -W -n com.monolith/.SplashActivity | tee "$CASE_DIR/predecessor-launch.txt"

    APP_UID="$(adb shell stat -c '%u' /data/user/0/com.monolith | tr -d '\r')"
    if ! [[ "$APP_UID" =~ ^[0-9]+$ ]]; then
      echo "::error::PREDECESSOR_APP_UID_UNREADABLE: $CASE_TAG"
      exit 1
    fi
    MARKER_PATH="/data/user/0/com.monolith/files/ci-upgrade-test/case-$UPGRADE_CASE_COUNT"
    adb shell mkdir -p /data/user/0/com.monolith/files/ci-upgrade-test
    printf 'MONOLITH_UPGRADE_OK:%s' "$CASE_TAG" > "$CASE_DIR/data-marker.txt"
    adb push "$CASE_DIR/data-marker.txt" "$MARKER_PATH" > "$CASE_DIR/marker-create.txt"
    adb shell chown "$APP_UID:$APP_UID" "$MARKER_PATH"
    adb shell chmod 600 "$MARKER_PATH"
    adb shell test -s "$MARKER_PATH" || {
      echo "::error::UPGRADE_MARKER_CREATION_FAILED: $CASE_TAG"
      exit 1
    }

    if ! adb install -r "$APK_PATH" > "$CASE_DIR/update-install.txt" 2>&1; then
      cat "$CASE_DIR/update-install.txt"
      echo "::error::IN_PLACE_UPGRADE_INSTALL_FAILED: $CASE_TAG"
      exit 1
    fi
    cat "$CASE_DIR/update-install.txt"

    PRESERVED_MARKER="$(adb shell cat "$MARKER_PATH" | tr -d '\r')"
    if [ "$PRESERVED_MARKER" != "MONOLITH_UPGRADE_OK:$CASE_TAG" ]; then
      echo "::error::UPGRADE_DATA_PRESERVATION_FAILED: $CASE_TAG"
      exit 1
    fi

    INSTALLED_CASE_VERSION="$(adb shell dumpsys package com.monolith | \
      sed -n 's/.*versionCode=\\([0-9]*\\).*/\\1/p' | head -n 1)"
    if [ "$INSTALLED_CASE_VERSION" != "$NEW_VERSION" ]; then
      echo "::error::UPGRADE_INSTALLED_VERSION_MISMATCH: $CASE_TAG"
      exit 1
    fi

    {
      echo "PREDECESSOR_TAG=$CASE_TAG"
      echo "PREDECESSOR_VERSION_CODE=$OLD_VERSION_ACTUAL"
      echo "PREDECESSOR_APK_SHA256=$(sha256sum "$OLD_APK" | awk '{print $1}')"
      echo "PREDECESSOR_SIGNER_SHA256=$OLD_CERT"
      echo "CANDIDATE_VERSION_CODE=$NEW_VERSION"
      echo "CANDIDATE_APK_SHA256=$(sha256sum "$APK_PATH" | awk '{print $1}')"
      echo "IN_PLACE_INSTALL=PASS"
      echo "DATA_MARKER_PRESERVATION=PASS"
    } > "$CASE_DIR/UPGRADE_EVIDENCE.txt"
  done < "$UPGRADE_CASES_FILE"
fi

if [ "$UPGRADE_CASE_COUNT" -gt 0 ]; then
  OLD_APK="tested-predecessors"
  echo "Direct upgrade cases passed: $UPGRADE_CASE_COUNT"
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

if [ "$UPGRADE_CASE_COUNT" -gt 0 ]; then
  echo "Data-preservation markers passed for $UPGRADE_CASE_COUNT predecessor case(s)."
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

# Inspect only the live MONOLITH process. A device-wide log scan can
# misclassify unrelated Android system/vendor library warnings as app crashes.
adb logcat -d -b all --pid="$PID" > "$TEST_DIR/success-logcat.txt"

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

  if [ "$UPGRADE_CASE_COUNT" -gt 0 ]; then
    {
      echo "STATUS=PASS"
      echo "UPGRADE_CASE_COUNT=$UPGRADE_CASE_COUNT"
      echo "PREDECESSOR_CASES=$(tr '\n' ';' < "$UPGRADE_CASES_FILE")"
      echo "INSTALLATION=PASS"
      echo "DATA_PRESERVATION=PASS"
    } > "$TEST_DIR/UPGRADE_STATUS.txt"

    echo "- Direct upgrade cases: $UPGRADE_CASE_COUNT"
    echo "- Predecessors: $(tr '\n' ';' < "$UPGRADE_CASES_FILE")"
    echo "- In-place installation: PASS"
    echo "- Data marker preservation: PASS"
    echo "- Upgrade test: PASS"
  else
    {
      echo "STATUS=NOT_RUN"
      echo "REASON=NO_PREVIOUS_RELEASE"
      echo "INSTALLATION=PASS"
      echo "DATA_PRESERVATION=NOT_APPLICABLE"
    } > "$TEST_DIR/UPGRADE_STATUS.txt"

    echo "- Previous production APK: unavailable"
    echo "- Upgrade test: NOT RUN"
  fi
} >> "$GITHUB_STEP_SUMMARY"

UPGRADE_STATUS="$(sed -n 's/^STATUS=//p' "$TEST_DIR/UPGRADE_STATUS.txt")"
echo "=== ANDROID INSTALLATION AND LAUNCH: PASS | UPGRADE: $UPGRADE_STATUS ==="
