#!/usr/bin/env bash
set -euo pipefail

app=dev.amacomputernerd.smartledger
tools="$ANDROID_HOME/build-tools/36.0.0"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_SERIAL=emulator-5582
emulator="$ANDROID_HOME/emulator/emulator"
if ! "$emulator" -list-avds | grep -Fx LedgerSmoke; then
  echo "::error::LedgerSmoke is not visible to the emulator in $ANDROID_AVD_HOME."
  exit 1
fi
if adb devices | grep -q "^$ANDROID_SERIAL[[:space:]]"; then
  echo "::error::Emulator port 5582 is already in use."
  exit 1
fi
work=$(mktemp -d)

cleanup() {
  if [[ -n "${emulator_pid:-}" ]]; then
    kill "$emulator_pid" 2>/dev/null || true
    wait "$emulator_pid" || true
  fi
  rm -f "$work"/{test.p12,smoke.apk,smoke.apk.idsig,emulator.log}
  rmdir "$work"
}
trap cleanup EXIT

# Test a copy of the exact release build without access to the production key.
keytool -genkeypair -keystore "$work/test.p12" -storepass android -keypass android \
  -alias smoke -keyalg RSA -keysize 2048 -validity 1 -dname CN=Disposable
"$tools/apksigner" sign --ks "$work/test.p12" --ks-pass pass:android \
  --out "$work/smoke.apk" "$1"

echo "Booting LedgerSmoke..."
"$emulator" -avd LedgerSmoke -port 5582 -no-window -no-audio \
  -no-snapshot -no-boot-anim -gpu swiftshader > "$work/emulator.log" 2>&1 &
emulator_pid=$!
started=$SECONDS
until [[ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null)" == 1 ]]; do
  if ! kill -0 "$emulator_pid" 2>/dev/null || (( SECONDS - started >= 240 )); then
    echo "::error::LedgerSmoke failed to boot after $((SECONDS - started)) seconds."
    cat "$work/emulator.log"
    exit 1
  fi
  sleep 2
done
echo "Emulator ready after $((SECONDS - started)) seconds."
adb emu avd name | grep -q '^LedgerSmoke'
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install --no-incremental "$work/smoke.apk"
adb shell am start -W -n "$app/.MainActivity"

# Activity Manager can report success before Compose crashes on the first frame.
for attempt in {1..15}; do
  sleep 1
  adb shell pidof "$app" > /dev/null || break
  if adb shell uiautomator dump /sdcard/window.xml > /dev/null &&
      ui=$(adb exec-out cat /sdcard/window.xml) &&
      [[ "$ui" == *"package=\"$app\""* && "$ui" == *'text="Overview"'* && "$ui" == *'text="Net balance"'* ]]; then
    echo "SmartLedger dashboard opened."
    exit 0
  fi
done
echo "::error::The optimized APK failed to reach the SmartLedger dashboard."
adb logcat -d -b crash
exit 1
