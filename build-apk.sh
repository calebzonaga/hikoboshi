#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"
CODE_NAMESPACE=dev.kotoba.launcher
APPLICATION_ID="${KOTOBA_APPLICATION_ID-$CODE_NAMESPACE}"
UNSIGNED="${KOTOBA_UNSIGNED:-0}"
if [[ "$UNSIGNED" != 0 && "$UNSIGNED" != 1 ]]; then
  echo 'KOTOBA_UNSIGNED must be 0 or 1' >&2; exit 1
fi
case "$APPLICATION_ID" in
  "$CODE_NAMESPACE") APP_LABEL='Hikoboshi Classic'; APK_NAME=kotoba-debug.apk ;;
  "$CODE_NAMESPACE.next") APP_LABEL='Hikoboshi'; APK_NAME=kotoba-next.apk ;;
  *) echo "Unsupported KOTOBA_APPLICATION_ID: $APPLICATION_ID" >&2; exit 1 ;;
esac
for file in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$JAR"; do
  if [[ ! -f "$file" ]]; then echo "Missing $file. See README.md." >&2; exit 1; fi
done
for cmd in javac jar keytool zip python3; do command -v "$cmd" >/dev/null || { echo "Missing $cmd" >&2; exit 1; }; done
OUT="$PWD/build/direct"
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
mkdir -p "$OUT" "$TMP"/{generated,classes,dex,assets}
cp -R app/src/main/assets/. "$TMP/assets/"
python3 scripts/assemble_dictionary.py "$TMP/assets/jmdict-v1.db" "$TMP/assets/daily-word-index.bin"
VERSION_CODE="$(sed -nE 's/^[[:space:]]*versionCode ([0-9]+)[[:space:]]*;?[[:space:]]*$/\1/p' app/build.gradle)"
VERSION_NAME="$(sed -nE 's/^[[:space:]]*versionName "([0-9.]+)"[[:space:]]*;?[[:space:]]*$/\1/p' app/build.gradle)"
[[ "$VERSION_CODE" =~ ^[0-9]+$ && "$VERSION_NAME" =~ ^[0-9]+(\.[0-9]+)+$ ]] || {
  echo 'Could not read Android version from app/build.gradle' >&2; exit 1;
}
NOTES="app/src/main/assets/whats-new.txt"
if [[ ! -f "$NOTES" ]] || [[ "$(head -n 1 "$NOTES")" != "$VERSION_NAME" ]] || [[ -z "$(sed '1d; /^[[:space:]]*$/d' "$NOTES")" ]]; then
  echo "Add English patch notes for $VERSION_NAME to $NOTES before building." >&2
  exit 1
fi
"$BT/aapt2" compile --dir app/src/main/res -o "$TMP/resources.zip"
sed -e "s/<manifest xmlns:android=/<manifest package=\"$APPLICATION_ID\" android:versionCode=\"$VERSION_CODE\" android:versionName=\"$VERSION_NAME\" xmlns:android=/" \
  -e 's/\${kotobaAppLabel}/'"$APP_LABEL"'/g' \
  -e 's/\${applicationId}/'"$APPLICATION_ID"'/g' \
  -e 's/\${kotobaMediaLabel}/'"$APP_LABEL"' — 再生/g' \
  app/src/main/AndroidManifest.xml > "$TMP/AndroidManifest.xml"
"$BT/aapt2" link -I "$JAR" --manifest "$TMP/AndroidManifest.xml" --min-sdk-version 29 --target-sdk-version 34 -A "$TMP/assets" --java "$TMP/generated" --custom-package "$CODE_NAMESPACE" -o "$TMP/resources.apk" "$TMP/resources.zip"
find app/src/main/java "$TMP/generated" -name '*.java' -print > "$TMP/sources.txt"
compiler=(--release 17)
# Some distribution runtimes split out the Java API metadata needed by --release.
if [[ "${KOTOBA_JAVA_SOURCE_TARGET:-0}" == 1 ]]; then compiler=(-source 17 -target 17); fi
javac -encoding UTF-8 "${compiler[@]}" -classpath "$JAR" -d "$TMP/classes" @"$TMP/sources.txt"
jar cf "$TMP/classes.jar" -C "$TMP/classes" .
"$BT/d8" --lib "$JAR" --min-api 29 --output "$TMP/dex" "$TMP/classes.jar"
cp "$TMP/resources.apk" "$TMP/unaligned.apk"
(cd "$TMP/dex" && zip -q "$TMP/unaligned.apk" classes*.dex)
"$BT/zipalign" -f 4 "$TMP/unaligned.apk" "$TMP/aligned.apk"
if [[ "$UNSIGNED" == 1 ]]; then
  unsigned_name="${APK_NAME%.apk}-unsigned.apk"
  "$BT/zipalign" -c 4 "$TMP/aligned.apk"
  mv "$TMP/aligned.apk" "$OUT/$unsigned_name"
  echo "$OUT/$unsigned_name"
  exit 0 # Never resolve/create a signing key in the unsigned job.
fi
KEY="${KOTOBA_KEYSTORE:-$HOME/.android/debug.keystore}"
ALIAS="${KOTOBA_KEY_ALIAS:-androiddebugkey}"
if [[ -z "${KOTOBA_KEYSTORE:-}" && ! -f "$KEY" ]]; then
  mkdir -p "$(dirname "$KEY")"
  keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias "$ALIAS" -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US'
fi
"$BT/apksigner" sign --ks "$KEY" --ks-key-alias "$ALIAS" \
  --ks-pass "${KOTOBA_STORE_PASS:-pass:android}" --key-pass "${KOTOBA_KEY_PASS:-pass:android}" \
  --out "$TMP/kotoba.apk" "$TMP/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$TMP/kotoba.apk"
"$BT/zipalign" -c 4 "$TMP/kotoba.apk"
mv "$TMP/kotoba.apk" "$OUT/$APK_NAME"
echo "$OUT/$APK_NAME"
