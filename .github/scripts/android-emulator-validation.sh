
#!/usr/bin/env bash
set -Eeuo pipefail

mkdir -p "$TEST_DIR"

TEST_LOG="$TEST_DIR/android-instrumentation.log"
TEST_STATUS=0

echo "Running MONOLITH database instrumentation tests..."

if gradle --no-daemon --stacktrace connectedDebugAndroidTest \
    > "$TEST_LOG" 2>&1; then
  TEST_STATUS=0
else
  TEST_STATUS=$?
fi

cat "$TEST_LOG"

if [ "$TEST_STATUS" -ne 0 ]; then
  echo "ANDROID_INSTRUMENTATION_STATUS=FAIL"
  echo "ANDROID_INSTRUMENTATION_EXIT_CODE=$TEST_STATUS"

  adb devices -l \
    > "$TEST_DIR/android-test-devices.txt" 2>&1 || true

  adb logcat -d -b all \
    > "$TEST_DIR/android-test-logcat.txt" 2>&1 || true

  for REPORT_DIR in \
    "$GITHUB_WORKSPACE/app/build/reports/androidTests" \
    "$GITHUB_WORKSPACE/app/build/outputs/androidTest-results"; do

    if [ -d "$REPORT_DIR" ]; then
      REPORT_NAME="${REPORT_DIR##*/}"
      mkdir -p "$TEST_DIR/$REPORT_NAME"
      cp -a "$REPORT_DIR/." "$TEST_DIR/$REPORT_NAME/" || true
    fi
  done

  echo "::error::ANDROID_INSTRUMENTATION_TESTS_FAILED"
  exit "$TEST_STATUS"
fi

echo "Database instrumentation tests passed."

bash "$GITHUB_WORKSPACE/.github/scripts/android-validation.sh"
