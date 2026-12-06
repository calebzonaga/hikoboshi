#!/usr/bin/env bash
set -euo pipefail
sdk="$ANDROID_HOME"; bt="$sdk/build-tools/35.0.0"; platform="$sdk/platforms/android-35/android.jar"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex"
dir=qa/release42/instrument
javac -source 17 -target 17 -encoding UTF-8 -cp "$platform" -d "$tmp/classes" "$dir/ReaderTest.java"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$bt/d8" --min-api 29 --lib "$platform" --output "$tmp/dex" "$tmp/classes.jar"
"$bt/aapt2" link -I "$platform" --manifest "$dir/AndroidManifest.xml" --min-sdk-version 29 --target-sdk-version 34 -o "$tmp/unsigned.apk"
(cd "$tmp/dex" && zip -q "$tmp/unsigned.apk" classes.dex)
"$bt/zipalign" -f 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
"$bt/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android --out "$tmp/test.apk" "$tmp/aligned.apk"
adb install --no-streaming "$tmp/test.apk"
timeout 125 adb shell am instrument -w qa.hikoboshi.reader42/.ReaderTest | tee "$E/reader-instrumentation.txt"
grep -Fx PASS_READER_RUBY_TOGGLE_NEUTRAL "$E/reader-instrumentation.txt"
