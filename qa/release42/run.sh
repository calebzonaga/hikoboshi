#!/usr/bin/env bash
set -euo pipefail
apt="$ANDROID_HOME"; export E="$PWD/qa-evidence"
export ANDROID_SERIAL=emulator-5554
export ANDROID_USER_HOME="$RUNNER_TEMP/hikoboshi-042"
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
if [[ "${1:?case}" != reader ]]; then
  command -v ffmpeg || { sudo apt-get -qq update && sudo apt-get -qq install -y ffmpeg; }
  export JAVA_HOME="$JAVA_HOME_21_X64"
  bash qa/release42/wave/build.sh
  apk=qa/release42/wave/out
  "$ANDROID_HOME/build-tools/35.0.0/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$apk/test.apk" "$apk/unsigned-aligned.apk"
fi
echo no | avdmanager create avd --name HikoboshiRegression42 --package "$img" --force
audio=(-no-audio)
if [[ "$1" = pcm ]]; then
  export QEMU_AUDIO_DRV=alsa
  cat > "$RUNNER_TEMP/hiko-alsa.conf" <<'EOF'
pcm.!default { type null }
ctl.!default { type hw card 0 }
EOF
  export ALSA_CONFIG_PATH="$RUNNER_TEMP/hiko-alsa.conf"
  audio=()
fi
adb start-server
emulator -avd HikoboshiRegression42 -port 5554 -no-window "${audio[@]}" -no-snapshot -no-boot-anim -gpu swiftshader_indirect -accel on -memory 2048 -cores 2 >"$E/emulator.log" 2>&1 &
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
for i in $(seq 1 150); do
  kill -0 "$pid"
  if [[ "$(timeout 3 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]]; then break; fi
  sleep 1
done
test "$(adb emu avd name | head -1 | tr -d '\r')" = HikoboshiRegression42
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
if [[ "${1:?case}" = reader ]]; then
  bash qa/release42/instrument/run.sh
else
  adb install --no-streaming "$apk/test.apk"
  if [[ "$1" = synthetic ]]; then
    timeout 120 adb shell am instrument -w dev.hikoboshi.wavefixture/.WaveRunner | tee "$E/wave.txt"
    grep -q COVERED_WAVE_PASS "$E/wave.txt"
  else
    adb shell pm grant dev.kotoba.launcher.next android.permission.RECORD_AUDIO
    timeout 130 adb shell am instrument -w dev.hikoboshi.wavefixture/.RealWaveRunner | tee "$E/wave.txt"
    grep -q REAL_WAVE_PASS "$E/wave.txt"
  fi
fi
