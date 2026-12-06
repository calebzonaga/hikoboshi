#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Android 35 SDK required}"
: "${JAVA_HOME:?JDK 17 or 21 required}"
B="$ANDROID_HOME/build-tools/35.0.0"
A="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p out/{classes,dex,assets}
export PATH="$JAVA_HOME/bin:$PATH"
ffmpeg -v error -y -f lavfi -i "aevalsrc=0.09*sin(2*PI*(273*t+31*t*t))+0.05*sin(2*PI*513*t):s=44100:d=40" -codec:a libmp3lame -b:a 48k out/assets/fixture.mp3
javac -encoding UTF-8 -source 11 -target 11 -cp "$A" -d out/classes WaveRunner.java RealWaveRunner.java ToneProvider.java GrantTone.java
"$B/d8" --min-api 29 --lib "$A" --output out/dex $(find out/classes -name '*.class')
"$B/aapt2" link -I "$A" --manifest AndroidManifest.xml -A out/assets -0 mp3 -o out/unsigned.apk
(cd out/dex && zip -q ../unsigned.apk classes.dex)
"$B/zipalign" -f 4 out/unsigned.apk out/unsigned-aligned.apk
