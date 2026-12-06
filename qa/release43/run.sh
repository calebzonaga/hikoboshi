#!/usr/bin/env bash
set -euo pipefail
E="$PWD/qa-evidence"; mkdir -p "$E"
export JAVA_HOME="$JAVA_HOME_21_X64"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_USER_HOME="$RUNNER_TEMP/hiko43-guest"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
for v in 41 42; do
  curl -fLsS --retry 2 "https://github.com/calebzonaga/hikoboshi/releases/download/v0.2.$v/Hikoboshi-0.2.$v-standalone.apk" -o "$RUNNER_TEMP/official$v.apk"
done
export TEST_CHECKOUT="$RUNNER_TEMP/hiko43-fixture"
mkdir "$TEST_CHECKOUT"
git archive HEAD | tar -xC "$TEST_CHECKOUT"
bash qa/release43/build-test.sh "$TEST_CHECKOUT" "$RUNNER_TEMP/official41.apk" "$RUNNER_TEMP/official42.apk"
test -c /dev/kvm
sudo setfacl -m "u:$(id -un):rw" /dev/kvm
img='system-images;android-35;default;x86_64'
sdkmanager --install emulator platform-tools "$img"
echo no | avdmanager create avd --name HikoboshiUpdater43 --package "$img" --force
adb start-server
emulator -avd HikoboshiUpdater43 -port 5554 -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader -accel on -memory 2048 -cores 2 >"$E/emulator.log" 2>&1 &
pid=$!
export ANDROID_SERIAL=emulator-5554
cleanup() { timeout 8 adb logcat -d -t 300 >"$E/logcat.txt" || true; kill "$pid" 2>/dev/null || true; }
trap cleanup EXIT
for i in $(seq 1 130); do
  kill -0 "$pid"
  if [[ "$(timeout 4 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]]; then break; fi
  sleep 1
done
test "$(adb emu avd name | head -1 | tr -d '\r')" = HikoboshiUpdater43
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1
echo VERIFIED_DISPOSABLE_AVD
adb shell settings put global animator_duration_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global window_animation_scale 0
adb shell wm size 540x1170
adb shell wm density 240
python3 qa/release43/run-test.py "$ANDROID_HOME/platform-tools/adb" 5037 emulator-5554 "$TEST_CHECKOUT/build/direct/kotoba-next.apk" "$RUNNER_TEMP/official41.apk" "$RUNNER_TEMP/official42.apk" "$E" | tee "$E/fixture.log"
grep -Fx 'PASS valid' "$E/fixture.log"
grep -Fx 'PASS bad-sha' "$E/fixture.log"
grep -Fx 'PASS wrong-track' "$E/fixture.log"
grep -Fx 'PASS no launcher crashes' "$E/fixture.log"
