#!/usr/bin/env bash
# Tests and lint, summed up in a few lines. Usage: scripts/check.sh [--install]  (--install: debug APK on the emulator)
set -uo pipefail
cd "$(dirname "$0")/.."
# Android Studio's JDK (25) when JAVA_HOME isn't set: the one Studio and CI build with too
: "${JAVA_HOME:=$HOME/.local/share/JetBrains/Toolbox/apps/android-studio/jbr}"
export JAVA_HOME
tasks=(:core:jvmTest :app:testPlayDebugUnitTest :app:lintPlayDebug :app:assembleFossDebug)
[[ "${1:-}" == "--install" ]] && tasks+=(:app:assemblePlayDebug)
out=$(./gradlew -q "${tasks[@]}" 2>&1); code=$?
grep -E "^e: " <<<"$out" | head -20
python3 - <<'PY'
import glob, re, html
tot = fail = 0
for f in glob.glob('android/app/build/test-results/testPlayDebugUnitTest/*.xml') + glob.glob('core/build/test-results/jvmTest/*.xml'):
    s = open(f).read()
    m = re.search(r'tests="(\d+)".*?failures="(\d+)" errors="(\d+)"', s)
    tot += int(m[1]); fail += int(m[2]) + int(m[3])
    for name, msg in re.findall(r'<testcase name="([^"]+)"[^>]*>\s*<(?:failure|error) message="([^"]{0,300})', s):
        print('FAIL', name, html.unescape(msg))
try:
    s = open('android/app/build/reports/lint-results-playDebug.xml').read()
    issues = len(re.findall(r'<issue\s', s))
    errors = len(re.findall(r'severity="Error"', s))
    lint = f"lint {issues} warnings ({errors} errors)"
except FileNotFoundError:
    lint = "lint: no report"
print(f"tests {tot}, failed {fail}; {lint}")
PY
if [[ "${1:-}" == "--install" && $code -eq 0 ]]; then
  adb="$HOME/Android/Sdk/platform-tools/adb"
  device_serial="${ANDROID_SERIAL:-emulator-5554}"
  "$adb" -s "$device_serial" install -r android/app/build/outputs/apk/play/debug/app-play-debug.apk >/dev/null && "$adb" -s "$device_serial" shell am start -n it.gabrielegroppo.pallino/me.pallino.MainActivity >/dev/null && echo "installed on the emulator"
fi
exit $code
