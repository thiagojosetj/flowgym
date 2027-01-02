#!/usr/bin/env bash
# CI only. Start a disposable AVD and address it explicitly in every adb command.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_OS:-}" == Linux &&
   "${RUNNER_ENVIRONMENT:-}" == github-hosted && "${GITHUB_REPOSITORY:-}" == thiagojosetj/flowgym ]] || {
  echo "This check needs an isolated GitHub-hosted Linux runner." >&2
  exit 1
}

# A fresh AOSP image has an Android installer without a separate Play account or scanner.
mode=${1:-gate}
case "$mode" in
  gate) image='system-images;android-35;google_apis;x86_64' ;;
  upgrade) image='system-images;android-35;default;x86_64' ;;
  *) echo "Unknown emulator check." >&2; exit 1 ;;
esac
serial=emulator-5556
device() { adb -s "$serial" "$@"; }

sdkmanager "emulator" "platform-tools" "$image"
export ANDROID_AVD_HOME="$RUNNER_TEMP/flowgym-avds"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -n flowgym -k "$image" --device pixel_6
adb start-server
"$ANDROID_HOME/emulator/emulator" @flowgym -port 5556 -no-window -no-audio \
  -no-snapshot -no-boot-anim -gpu swiftshader_indirect -accel on \
  > "$RUNNER_TEMP/emulator.log" 2>&1 &
pid=$!
cleanup() {
  if (( $? != 0 )); then tail -n 60 "$RUNNER_TEMP/emulator.log"; fi
  kill "$pid" 2>/dev/null || true
}
trap cleanup EXIT
for _ in {1..150}; do
  kill -0 "$pid"
  if [[ "$(device shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then
    break
  fi
  sleep 2
done
[[ "$(device shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
[[ "$(device shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
device shell input keyevent KEYCODE_WAKEUP
device shell wm dismiss-keyguard
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
  device shell settings put global "$scale" 0
done
device shell settings put secure show_ime_with_hard_keyboard 1

if [[ "$mode" == upgrade ]]; then
  export ANDROID_SERIAL="$serial"
  python3 -B ../tools/workout_probe/build.py "$RUNNER_TEMP/flowgym-workout-probe.apk"
  device shell wm size 1080x1920
  device shell wm density 420
  device shell settings put system accelerometer_rotation 0
  device shell settings put system user_rotation 0
  directory="$RUNNER_TEMP/flowgym-public"
  python3 -B ../tools/check_public_upgrade.py "$directory/base.apk" "$directory/current.apk" \
    19 "$(cat "$directory/code")"
  exit 0
fi

# Grant notifications on this test installation so the service test can inspect the shade.
apk=app/build/outputs/apk
device install -g "$apk/debug/app-debug.apk"
device install "$apk/androidTest/debug/app-debug-androidTest.apk"
package=io.github.thiagojosetj.flowgym
device shell am instrument -w "$package.debug.test/androidx.test.runner.AndroidJUnitRunner" \
  | tr -d '\r' | tee "$RUNNER_TEMP/instrumentation.log"
# adb can exit successfully even for a failed test run.
expected=$(grep -rhE '^[[:space:]]*@Test([[:space:](]|$)' app/src/androidTest/java --include='*.java' | wc -l)
(( expected > 0 ))
grep -Fxq "OK ($expected tests)" "$RUNNER_TEMP/instrumentation.log"

# Smoke-test the minified APK with the runner's disposable debug key. The signed
# test copy stays outside the artifact directory and is never offered as an update.
test_apk="$RUNNER_TEMP/flowgym-smoke.apk"
"$ANDROID_HOME/build-tools/37.0.0/apksigner" sign \
  --ks "${ANDROID_USER_HOME:-$HOME/.android}/debug.keystore" \
  --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android \
  --out "$test_apk" "$apk/release/app-release-unsigned.apk"
device install "$test_apk"
device shell am start -W -n "$package/io.github.thiagojosetj.gym.ui.MainActivity" \
  | tr -d '\r' | tee "$RUNNER_TEMP/startup.log"
grep -Fxq 'Status: ok' "$RUNNER_TEMP/startup.log"
for attempt in {1..10}; do
  device shell uiautomator dump "/sdcard/flowgym-$attempt.xml" >/dev/null || true
  if device exec-out cat "/sdcard/flowgym-$attempt.xml" > "$RUNNER_TEMP/flowgym-home.xml" \
      && grep -Fq "package=\"$package\"" "$RUNNER_TEMP/flowgym-home.xml" \
      && grep -Fq 'Pronto para treinar?' "$RUNNER_TEMP/flowgym-home.xml"; then
    echo "Release home screen rendered."
    exit 0
  fi
  sleep 1
done
echo "Release home screen did not render." >&2
exit 1
