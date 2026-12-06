#!/usr/bin/env bash
set -euo pipefail
export JAVA_HOME="${JAVA_HOME_21_X64:-${JAVA_HOME:?}}"
b="$ANDROID_HOME/build-tools/35.0.0"
d=qa/release40/eq
bash "$d/build.sh"
"$b/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android --out "$d/out/test.apk" "$d/out/unsigned-aligned.apk"
adb install --no-streaming "$d/out/test.apk"
adb shell am start -W -n dev.hikoboshi.eqfixture/.GrantTone
timeout 100 adb shell am instrument -w dev.hikoboshi.eqfixture/.EqRunner | tee "$E/eq-instrumentation.txt"
grep -F 'EQ_GATE_PASS nativePositionMs=' "$E/eq-instrumentation.txt"
