#!/usr/bin/env bash
set -euo pipefail
apt="$ANDROID_HOME"; export E="$PWD/qa-evidence"
export ANDROID_SERIAL=emulator-5554
export ANDROID_USER_HOME="$RUNNER_TEMP/hikoboshi-040"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$E" "$ANDROID_AVD_HOME"
sdk="$apt/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$sdk" ]]; then sdk="$(find "$apt/cmdline-tools" -name sdkmanager -type f | sort -V | tail -1)"; fi
test -x "$sdk"
export PATH="$(dirname "$sdk"):$apt/emulator:$apt/platform-tools:$PATH"
test -c /dev/kvm
sudo setfacl -m "u:$(id -un):rw" /dev/kvm
test -r /dev/kvm && test -w /dev/kvm
img='system-images;android-35;default;x86_64'
sdkmanager --install emulator platform-tools "$img"
emulator -accel-check
echo no | avdmanager create avd --name HikoboshiDevice40 --package "$img" --force
emulator -avd HikoboshiDevice40 -port 5554 -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader -accel on -memory 2048 -cores 2 >"$E/emulator.log" 2>&1 &
pid=$!
finish() {
  set +e
  timeout 8 adb exec-out screencap -p > "$E/final-window.png"
  timeout 8 adb shell dumpsys window > "$E/final-window.txt"
  timeout 10 adb logcat -d -t 300 > "$E/logcat.txt"
  timeout 10 adb logcat -b crash -d > "$E/crashes.txt"
  kill "$pid" 2>/dev/null
}
trap finish EXIT
adb start-server
for i in $(seq 1 150); do
  kill -0 "$pid"
  if [[ "$(timeout 3 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]]; then break; fi
  sleep 1
done
test "$(adb emu avd name | head -1 | tr -d '\r')" = HikoboshiDevice40
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1
adb root
timeout 30 adb wait-for-device
test "$(adb shell id -u | tr -d '\r')" = 0
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell wm size 360x780
adb shell wm density 160
adb install --no-streaming build/direct/kotoba-next.apk
case "${1:-}" in
  backup) bash qa/release40/instrument/run-backup.sh ;;
  eq) bash qa/release40/instrument/run-eq.sh ;;
  *) exit 2 ;;
esac
