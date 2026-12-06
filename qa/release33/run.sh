#!/usr/bin/env bash
set -euo pipefail
E="$PWD/qa-evidence"; export E
S="$ANDROID_HOME"; B="$S/build-tools/35.0.0"; A="$S/platform-tools/adb"
mkdir -p "$E"
tools_bin="$S/cmdline-tools/latest/bin"
if [[ ! -x "$tools_bin/sdkmanager" ]]; then
  sdm="$(find "$S/cmdline-tools" -type f -name sdkmanager | sort -V | tail -1)"
  test -n "$sdm"
  tools_bin="$(dirname "$sdm")"
fi
export PATH="$tools_bin:$S/platform-tools:$S/emulator:$PATH"
export ANDROID_USER_HOME="$RUNNER_TEMP/hikoboshi-android"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
img='system-images;android-29;default;x86_64'
sdkmanager --install "$img" 'build-tools;35.0.0' 'platforms;android-35'
if ! command -v ffmpeg >/dev/null; then sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg; fi
test -e /dev/kvm
sudo chmod a+rw /dev/kvm
echo no | avdmanager create avd --name Release33HostedQA --package "$img" --path "$ANDROID_AVD_HOME/Release33HostedQA.avd" --force
test -s "$ANDROID_AVD_HOME/Release33HostedQA.ini"
emulator -list-avds | grep -Fx Release33HostedQA
emulator -avd Release33HostedQA -port 5554 -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect -accel on -memory 2048 -cores 2 >"$E/emulator.log" 2>&1 &
EP=$!
export ANDROID_SERIAL=emulator-5554
finish() {
  set +e
  timeout 10 adb logcat -d -t 400 >"$E/logcat.txt"
  timeout 10 adb logcat -b crash -d >"$E/crashes.txt"
  kill "$EP" 2>/dev/null
  rm -f "$E/"*.apk "$E/"*.idsig "$E/debug.p12"
  rm -rf "$E/classes" "$E/dex"
}
trap finish EXIT
for f in baseline candidate; do
 "$B/apksigner" verify --print-certs "$E/$f.apk" >"$E/$f-signer.txt"
 grep -Fq 'Signer #1 certificate SHA-256 digest: 7586f198afc85144eadfa121d24da8ac31b5cf2d01aca6ec5db872391f4532cd' "$E/$f-signer.txt"
done
grep -q '^package:' <("$B/aapt2" dump badging "$E/candidate.apk")
mkdir -p "$E/classes" "$E/dex"
javac --release 17 -cp "$S/platforms/android-35/android.jar" -d "$E/classes" qa/release33/fixture/*.java
jar cf "$E/classes.jar" -C "$E/classes" .
"$B/d8" --min-api 29 --lib "$S/platforms/android-35/android.jar" --output "$E/dex" "$E/classes.jar"
"$B/aapt2" link -I "$S/platforms/android-35/android.jar" --manifest qa/release33/fixture/AndroidManifest.xml -o "$E/fixture-unsigned.apk"
(cd "$E/dex" && zip -q "$E/fixture-unsigned.apk" classes.dex)
keytool -genkeypair -keystore "$E/debug.p12" -storepass android -keypass android -alias fixture -keyalg RSA -validity 5 -dname 'CN=Synthetic QA only'
"$B/apksigner" sign --ks "$E/debug.p12" --ks-key-alias fixture --ks-pass pass:android --out "$E/fixture.apk" "$E/fixture-unsigned.apk"
ffmpeg -loglevel error -f lavfi -i sine=frequency=440:duration=75 -metadata title=QA-Beta-Tone -q:a 9 -y "$E/QA-Beta-Tone.mp3"
adb start-server
for i in $(seq 1 75); do
  if ! kill -0 "$EP" 2>/dev/null; then cat "$E/emulator.log"; exit 1; fi
  [[ "$(timeout 4 adb get-state 2>/dev/null || true)" != device ]] || break
  sleep 2
done
if [[ "$(timeout 4 adb get-state 2>/dev/null || true)" != device ]]; then cat "$E/emulator.log"; exit 1; fi
for i in $(seq 1 180); do
  kill -0 "$EP"
  if [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; then break; fi
  sleep 1
done
test "$(adb emu avd name | head -1 | tr -d '\r')" = Release33HostedQA
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1
adb root
timeout 30 adb wait-for-device
test "$(adb shell id -u | tr -d '\r')" = 0
adb shell wm size 360x780
adb shell wm density 160
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
python3 -u qa/release33/smoke.py | tee "$E/results.txt"
