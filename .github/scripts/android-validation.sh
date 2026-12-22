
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

if [ "$NEW_VERSION" != "$EXPECTED_VERSION_CODE" ]; then
  echo "::error::APK_VERSION_CHANGED_AFTER_VALIDATION"
  exit 1
fi

PREVIOUS_TAG=""
OLD_APK=""

if [ "$IS_RELEASE_RUN" = "true" ]; then
  echo "Looking for the newest previously published official MONOLITH APK..."
  PREVIOUS_TAG="$(
    gh api "repos/$GITHUB_REPOSITORY/releases?per_page=100" \
      --paginate \
      --slurp \
      --jq '[.[][] | select(.draft == false and .prerelease == false) | select(any(.assets[]; .name == "app-release.apk"))][0].tag_name // empty'
  )"
fi

if [ -n "$PREVIOUS_TAG" ]; then
  echo "Upgrade predecessor: published official release $PREVIOUS_TAG"
  mkdir -p "$TEST_DIR/previous"
  gh release download "$PREVIOUS_TAG" \
    --repo "$GITHUB_REPOSITORY" \
    --pattern 'app-release.apk' \
    --dir "$TEST_DIR/previous"
  OLD_APK="$TEST_DIR/previous/app-release.apk"
  test -s "$OLD_APK"
elif [ "$IS_RELEASE_RUN" = "true" ]; then
  echo "No published release asset exists; searching prior main-branch production build artifacts."
  mkdir -p "$TEST_DIR/previous"
  while IFS=

if [ -n "$OLD_APK" ]; then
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

  validate_version_transition() {
    local candidate="$1"
    local predecessor="$2"
    [[ "$candidate" =~ ^[0-9]+$ ]] && \
      [[ "$predecessor" =~ ^[0-9]+$ ]] && \
      [ "$candidate" -gt "$predecessor" ]
  }

  # Prove the transition rule rejects equal and lower version codes.
  if validate_version_transition 19 19; then
    echo "::error::VERSION_VALIDATOR_ACCEPTED_EQUAL_VERSION_CODES"
    exit 1
  fi
  if validate_version_transition 18 19; then
    echo "::error::VERSION_VALIDATOR_ACCEPTED_LOWER_VERSION_CODE"
    exit 1
  fi
  if ! validate_version_transition 2758 19; then
    echo "::error::VERSION_VALIDATOR_REJECTED_LARGE_VERSION_GAP"
    exit 1
  fi
  echo "Version transition self-tests: equal=REJECTED, lower=REJECTED, large-gap=ACCEPTED."

  if [ -z "$OLD_VERSION" ] || ! validate_version_transition "$NEW_VERSION" "$OLD_VERSION"; then
    echo "::error::UPGRADE_VERSION_CODE_NOT_INCREASING"
    echo "Previous versionCode: $OLD_VERSION"
    echo "Candidate versionCode: $NEW_VERSION"
    exit 1
  fi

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

  if [ -z "$OLD_CERT" ] || [ -z "$NEW_CERT" ]; then
    echo "::error::UPGRADE_SIGNING_CERTIFICATE_UNREADABLE"
    exit 1
  fi

  echo "Previous signer SHA-256: $OLD_CERT"
  echo "Candidate signer SHA-256: $NEW_CERT"
  if [ "$OLD_CERT" != "$NEW_CERT" ]; then
    echo "::error::PRODUCTION_SIGNING_CERTIFICATE_CHANGED"
    echo "The official update path requires the same production signing certificate."
    exit 1
  fi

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
  if ! adb install -r "$APK_PATH" > "$TEST_DIR/update-install.txt" 2>&1; then
    cat "$TEST_DIR/update-install.txt"
    if grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE" "$TEST_DIR/update-install.txt"; then
      echo "::error::UPGRADE_SIGNING_CERTIFICATE_OR_LINEAGE_INCOMPATIBLE"
    else
      echo "::error::UPGRADE_INSTALL_FAILED"
    fi
    exit 1
  fi
  cat "$TEST_DIR/update-install.txt"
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

if [ -n "$OLD_APK" ]; then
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

  if [ -n "$OLD_APK" ]; then
    {
      echo "STATUS=PASS"
      echo "SOURCE_TAG=${PREVIOUS_TAG:-NO_PREVIOUS_PRODUCTION_RELEASE}"
      echo "INSTALLATION=PASS"
      echo "DATA_PRESERVATION=PASS"
    } > "$TEST_DIR/UPGRADE_STATUS.txt"

    echo "- Upgrade source: ${PREVIOUS_TAG:-NO_PREVIOUS_PRODUCTION_RELEASE}"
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
\\t' read -r RUN_ID RUN_NUMBER; do
    [ -n "$RUN_ID" ] || continue
    CANDIDATE_DIR="$TEST_DIR/previous/run-$RUN_ID"
    mkdir -p "$CANDIDATE_DIR"
    if gh run download "$RUN_ID" \
        --repo "$GITHUB_REPOSITORY" \
        --name "monolith-validation-$RUN_ID-1" \
        --dir "$CANDIDATE_DIR" >/dev/null 2>&1 && \
       [ -s "$CANDIDATE_DIR/app-release.apk" ]; then
      OLD_APK="$CANDIDATE_DIR/app-release.apk"
      PREVIOUS_TAG="actions-run-$RUN_NUMBER"
      echo "Upgrade predecessor: actual production APK from $PREVIOUS_TAG"
      break
    fi
    rm -rf "$CANDIDATE_DIR"
  done < <(
    gh api "repos/$GITHUB_REPOSITORY/actions/runs?branch=main&event=push&per_page=100" \
      --paginate \
      --jq '.workflow_runs[] | [.id, .run_number] | @tsv'
  )
else
  OLD_APK=""
fi

if [ -z "$OLD_APK" ]; then
  echo "No earlier production APK is available; this run performs a clean-install check only."
fi

if [ -n "$OLD_APK" ]; then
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

  validate_version_transition() {
    local candidate="$1"
    local predecessor="$2"
    [[ "$candidate" =~ ^[0-9]+$ ]] && \
      [[ "$predecessor" =~ ^[0-9]+$ ]] && \
      [ "$candidate" -gt "$predecessor" ]
  }

  # Prove the transition rule rejects equal and lower version codes.
  if validate_version_transition 19 19; then
    echo "::error::VERSION_VALIDATOR_ACCEPTED_EQUAL_VERSION_CODES"
    exit 1
  fi
  if validate_version_transition 18 19; then
    echo "::error::VERSION_VALIDATOR_ACCEPTED_LOWER_VERSION_CODE"
    exit 1
  fi
  if ! validate_version_transition 2758 19; then
    echo "::error::VERSION_VALIDATOR_REJECTED_LARGE_VERSION_GAP"
    exit 1
  fi
  echo "Version transition self-tests: equal=REJECTED, lower=REJECTED, large-gap=ACCEPTED."

  if [ -z "$OLD_VERSION" ] || ! validate_version_transition "$NEW_VERSION" "$OLD_VERSION"; then
    echo "::error::UPGRADE_VERSION_CODE_NOT_INCREASING"
    echo "Previous versionCode: $OLD_VERSION"
    echo "Candidate versionCode: $NEW_VERSION"
    exit 1
  fi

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

  if [ -z "$OLD_CERT" ] || [ -z "$NEW_CERT" ]; then
    echo "::error::UPGRADE_SIGNING_CERTIFICATE_UNREADABLE"
    exit 1
  fi

  echo "Previous signer SHA-256: $OLD_CERT"
  echo "Candidate signer SHA-256: $NEW_CERT"
  if [ "$OLD_CERT" != "$NEW_CERT" ]; then
    echo "::error::PRODUCTION_SIGNING_CERTIFICATE_CHANGED"
    echo "The official update path requires the same production signing certificate."
    exit 1
  fi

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
  if ! adb install -r "$APK_PATH" > "$TEST_DIR/update-install.txt" 2>&1; then
    cat "$TEST_DIR/update-install.txt"
    if grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE" "$TEST_DIR/update-install.txt"; then
      echo "::error::UPGRADE_SIGNING_CERTIFICATE_OR_LINEAGE_INCOMPATIBLE"
    else
      echo "::error::UPGRADE_INSTALL_FAILED"
    fi
    exit 1
  fi
  cat "$TEST_DIR/update-install.txt"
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

if [ -n "$OLD_APK" ]; then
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

  if [ -n "$OLD_APK" ]; then
    {
      echo "STATUS=PASS"
      echo "SOURCE_TAG=${PREVIOUS_TAG:-NO_PREVIOUS_PRODUCTION_RELEASE}"
      echo "INSTALLATION=PASS"
      echo "DATA_PRESERVATION=PASS"
    } > "$TEST_DIR/UPGRADE_STATUS.txt"

    echo "- Upgrade source: ${PREVIOUS_TAG:-NO_PREVIOUS_PRODUCTION_RELEASE}"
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
