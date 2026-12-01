#!/usr/bin/env bash
# MONOLITH R8 evidence kit.
# Run from the repository root. Writes only to ./r8-evidence/ and Gradle build dirs.
# Usage:  bash r8-evidence.sh            (evidence + debug/release build + R8 inspection)
#         RUN_BUILD=0 bash r8-evidence.sh (evidence only, no build)
set -uo pipefail

OUT="${OUT:-r8-evidence}"
SRC="app/src/main"
mkdir -p "$OUT"
: > "$OUT/SUMMARY.txt"

status() { printf '%-36s %s\n' "$1" "$2" | tee -a "$OUT/SUMMARY.txt"; }

ev() {
  local name="$1" pat="$2"
  shift 2
  grep -rnE "$pat" "$@" > "$OUT/$name.txt" 2>/dev/null
  status "$name" "$(wc -l < "$OUT/$name.txt" | tr -d ' ') hits"
}

# ---------- 1. Identity: commit and blob SHA of every relevant file ----------
{
  echo "HEAD:   $(git rev-parse HEAD 2>&1)"
  echo "BRANCH: $(git rev-parse --abbrev-ref HEAD 2>&1)"
  echo "DIRTY:  $(git status --porcelain 2>/dev/null | wc -l | tr -d ' ') changed files"
  for f in app/build.gradle build.gradle settings.gradle gradle.properties \
           app/proguard-rules.pro "$SRC/AndroidManifest.xml" "$SRC/cpp/CMakeLists.txt"; do
    if [ -f "$f" ]; then echo "$f  $(git hash-object "$f")"; else echo "$f  MISSING"; fi
  done
} > "$OUT/01-identity.txt"
status "01-identity" "written"

# ---------- 2. Is the ProGuard file really missing? Any rules elsewhere? ----------
find . -type f \( -name '*.pro' -o -name 'proguard*.txt' -o -name 'consumer-rules*' \) \
  -not -path '*/build/*' -not -path './.git/*' > "$OUT/02-rules-files.txt"
grep -rnE "proguardFiles|consumerProguardFiles|minifyEnabled|shrinkResources|android\.enableR8" \
  --include=*.gradle --include=*.kts --include=gradle.properties . \
  2>/dev/null | grep -v '/build/' > "$OUT/02-r8-config.txt"
if [ -f app/proguard-rules.pro ]; then
  status "app/proguard-rules.pro" "PRESENT (do NOT overwrite)"
else
  status "app/proguard-rules.pro" "MISSING"
fi
status "rules files found" "$(wc -l < "$OUT/02-rules-files.txt" | tr -d ' ')"

# ---------- 3. Actual usage evidence (JNI, reflection, Gson, SQLCipher...) ----------
KT=(--include=*.kt --include=*.java)
ev 03-jni-kotlin     'external fun|System\.loadLibrary|System\.load\(|^\s*(public |private |static )*native ' "$SRC" "${KT[@]}"
ev 03-jni-cpp        'FindClass|GetMethodID|GetStaticMethodID|GetFieldID|GetStaticFieldID|RegisterNatives|JNI_OnLoad|NewGlobalRef|Java_com_monolith' "$SRC/cpp" --include=*.cpp --include=*.c --include=*.h --include=*.hpp
ev 04-reflection     'Class\.forName|getDeclaredMethod|getDeclaredField|getDeclaredConstructor|\.getMethod\(|\.getField\(|ServiceLoader|Proxy\.newProxyInstance' "$SRC" "${KT[@]}"
ev 05-gson           '@SerializedName|@Expose|TypeToken|GsonBuilder|Gson\(\)|fromJson|toJson' "$SRC" "${KT[@]}"
ev 05-retrofit       '@(GET|POST|PUT|DELETE|PATCH|Headers|Body|Streaming|Multipart)\b' "$SRC" "${KT[@]}"
ev 06-sqlcipher      'net\.zetetic|SupportOpenHelperFactory|loadLibs' "$SRC" "${KT[@]}"
ev 06-other-libs     'net\.lingala|LottieAnimation|AppGlideModule|SubjectSegment|MediaSessionService|MediaLibraryService' "$SRC" "${KT[@]}"
ev 07-keep-annotation '@Keep|androidx\.annotation\.Keep' "$SRC" "${KT[@]}"
ev 07-manifest-components '<(activity|service|receiver|provider)' "$SRC/AndroidManifest.xml"

# ---------- 4. Real builds ----------
if [ "${RUN_BUILD:-1}" != "1" ]; then
  status "assembleDebug / assembleRelease" "NOT RUN (RUN_BUILD=0)"
  echo; echo "Evidence written to $OUT/"; exit 0
fi

KS="$(pwd)/$OUT/local-test.p12"
PW="$(openssl rand -hex 16)"
trap 'rm -f "$KS"' EXIT
keytool -genkeypair -storetype PKCS12 -keystore "$KS" -storepass "$PW" -keypass "$PW" \
  -alias r8test -keyalg RSA -keysize 3072 -validity 30 \
  -dname "CN=MONOLITH Local R8 Test" -noprompt >/dev/null 2>&1 \
  || { status "temporary keystore" "FAIL (keytool)"; exit 1; }
export KEYSTORE_FILE="$KS" KEYSTORE_PASSWORD="$PW" KEY_ALIAS="r8test"

gradle --no-daemon --stacktrace assembleDebug   > "$OUT/08-assembleDebug.log"   2>&1; D=$?
gradle --no-daemon --stacktrace assembleRelease > "$OUT/09-assembleRelease.log" 2>&1; R=$?
[ "$D" -eq 0 ] && status "assembleDebug"   "PASS" || status "assembleDebug"   "FAIL (exit $D)"
[ "$R" -eq 0 ] && status "assembleRelease" "PASS" || status "assembleRelease" "FAIL (exit $R)"

# ---------- 5. R8 output inspection ----------
M="app/build/outputs/mapping/release"
for f in mapping.txt usage.txt seeds.txt configuration.txt missing_rules.txt; do
  [ -f "$M/$f" ] && cp "$M/$f" "$OUT/r8-$f"
done
[ -f "$M/mapping.txt" ] && status "R8 ran (mapping.txt)" "PASS" || status "R8 ran (mapping.txt)" "FAIL / NOT FOUND"
if [ -s "$M/missing_rules.txt" ]; then
  status "R8 missing_rules.txt" "WARN: non-empty -> $OUT/r8-missing_rules.txt"
else
  status "R8 missing_rules.txt" "none reported"
fi
grep -nEi "warning:|Missing class|R8:" "$OUT/09-assembleRelease.log" > "$OUT/10-r8-warnings.txt" 2>/dev/null
status "R8 warnings in log" "$(wc -l < "$OUT/10-r8-warnings.txt" | tr -d ' ') lines"

# APK existence, signature, native libs
APK="$(ls app/build/outputs/apk/release/*.apk 2>/dev/null | head -n 1)"
if [ -z "$APK" ]; then
  status "release APK" "FAIL / NOT FOUND"
else
  status "release APK" "PRESENT: $APK"
  BT="$(ls -d "${ANDROID_SDK_ROOT:-/nonexistent}"/build-tools/* 2>/dev/null | sort -V | tail -n 1)"
  if [ -n "$BT" ] && [ -x "$BT/apksigner" ]; then
    "$BT/apksigner" verify --print-certs "$APK" > "$OUT/11-apksigner.txt" 2>&1 \
      && status "apksigner verify" "PASS (temporary test key, not the release key)" \
      || status "apksigner verify" "FAIL"
  else
    status "apksigner verify" "NOT RUN (ANDROID_SDK_ROOT/build-tools missing)"
  fi
  unzip -Z1 "$APK" 2>/dev/null | grep -E '^lib/' > "$OUT/11-apk-native-libs.txt"
fi

# ---------- 6. Class fate: which app classes did R8 rename or remove? ----------
if [ -f "$OUT/r8-mapping.txt" ]; then
  awk '/^[^ #].* -> .*:$/ { n=$1; t=$3; sub(/:$/,"",t); if (n!=t && n ~ /^com\.monolith/) print n " -> " t }' \
    "$OUT/r8-mapping.txt" > "$OUT/12-renamed-app-classes.txt"
  status "app classes renamed by R8" "$(wc -l < "$OUT/12-renamed-app-classes.txt" | tr -d ' ')"
  if [ -f "$OUT/r8-usage.txt" ]; then
    grep -E '^com\.monolith' "$OUT/r8-usage.txt" > "$OUT/12-removed-app-classes.txt"
    status "app classes removed by R8" "$(wc -l < "$OUT/12-removed-app-classes.txt" | tr -d ' ')"
  fi

  # Automatic JNI check: every class the C++ side looks up by name must survive un-renamed.
  grep -rhoE 'FindClass\("[^"]+"\)' "$SRC/cpp" 2>/dev/null \
    | sed -E 's/FindClass\("([^"]+)"\)/\1/; s#/#.#g' | sort -u > "$OUT/13-jni-findclass.txt"
  : > "$OUT/13-jni-findclass-result.txt"
  while IFS= read -r C; do
    [ -z "$C" ] && continue
    case "$C" in com.monolith*) ;; *) echo "SKIP (framework/library class): $C" >> "$OUT/13-jni-findclass-result.txt"; continue ;; esac
    if grep -qxF "$C" <(cut -d' ' -f1 "$OUT/12-renamed-app-classes.txt"); then
      echo "BREAK (renamed): $C" >> "$OUT/13-jni-findclass-result.txt"
    elif [ -f "$OUT/12-removed-app-classes.txt" ] && grep -qxF "$C" "$OUT/12-removed-app-classes.txt"; then
      echo "BREAK (removed): $C" >> "$OUT/13-jni-findclass-result.txt"
    else
      echo "OK (kept): $C" >> "$OUT/13-jni-findclass-result.txt"
    fi
  done < "$OUT/13-jni-findclass.txt"
  status "JNI FindClass targets broken" "$(grep -c '^BREAK' "$OUT/13-jni-findclass-result.txt" | tr -d ' ')"
fi

status "ON-DEVICE run of minified APK" "NOT RUN (this script does not install or launch)"
echo; echo "Evidence written to $OUT/ (see SUMMARY.txt)"
