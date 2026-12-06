#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?point at an Android SDK with API 35 and build-tools 35.0.0}"
: "${JAVA_HOME:?point at a Java 17 or 21 JDK}"
B="$ANDROID_HOME/build-tools/35.0.0"
A="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p out/{assets,classes,dex}
export PATH="$JAVA_HOME/bin:$PATH"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'sine=frequency=554:sample_rate=44100:duration=40'   -af volume=0.06 -codec:a libmp3lame -b:a 48k out/assets/fixture.mp3
javac -encoding UTF-8 -source 11 -target 11 -cp "$A" -d out/classes EqRunner.java ToneProvider.java GrantTone.java
"$B/d8" --min-api 29 --lib "$A" --output out/dex $(find out/classes -name '*.class')
"$B/aapt2" link -I "$A" --manifest AndroidManifest.xml -A out/assets -0 mp3 -o out/unsigned.apk
(cd out/dex && zip -q ../unsigned.apk classes.dex)
"$B/zipalign" -f 4 out/unsigned.apk out/unsigned-aligned.apk
