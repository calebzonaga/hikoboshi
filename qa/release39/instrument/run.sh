#!/usr/bin/env bash
set -euo pipefail
sdk="$ANDROID_HOME"; bt="$sdk/build-tools/35.0.0"; platform="$sdk/platforms/android-35/android.jar"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex"
dir=qa/release39/instrument
javac --release 17 -encoding UTF-8 -cp "$platform" -d "$tmp/classes" "$dir/StationPlayerTest.java"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$bt/d8" --min-api 29 --lib "$platform" --output "$tmp/dex" "$tmp/classes.jar"
"$bt/aapt2" link -I "$platform" --manifest "$dir/AndroidManifest.xml" --min-sdk-version 29 --target-sdk-version 34 -o "$tmp/unsigned.apk"
(cd "$tmp/dex" && zip -q "$tmp/unsigned.apk" classes.dex)
"$bt/zipalign" -f 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
"$bt/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android --out "$tmp/test.apk" "$tmp/aligned.apk"
adb install --no-streaming "$tmp/test.apk"
adb shell am instrument -w qa.hikoboshi.layout39/.StationPlayerTest | tee "$E/instrumentation.txt"
adb pull /data/user/0/dev.kotoba.launcher.next/files/layout39-proof "$E" || true
grep -Fx PASS_EXACT_SOURCE_NATIVE_LAYOUT "$E/instrumentation.txt"
