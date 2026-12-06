#!/usr/bin/env bash
set -euo pipefail
# Args: dedicated QA checkout with exact .43 changes; actual official .41 APK; actual official .42 APK.
# Runs the build only. No release key, repository write, guest or production source access.
cd "$1"
old=$(realpath "$2")
future=$(realpath "$3")
sdk=${ANDROID_HOME:?}
tools="$sdk/build-tools/35.0.0"
official=7586f198afc85144eadfa121d24da8ac31b5cf2d01aca6ec5db872391f4532cd
for spec in "$old:43:0.2.41" "$future:44:0.2.42"; do
  IFS=: read -r file code name <<<"$spec"
  meta=$("$tools/aapt2" dump badging "$file")
  grep -Fq "package: name='dev.kotoba.launcher.next' versionCode='$code' versionName='$name'" <<<"$meta"
  "$tools/apksigner" verify --print-certs "$file" | grep -F "certificate SHA-256 digest: $official" >/dev/null
done
printf '%s  %s\n' e73eecda7708df5e832340d5077ddbfa25b06a3c2175ee4d47efa97f528f6691 "$future" | sha256sum -c -
kdir=$(mktemp -d "${TMPDIR:-/tmp}/hiko-ticket-debug.XXXXXX")
export KOTOBA_KEYSTORE="$kdir/qa.keystore"
export KOTOBA_APPLICATION_ID=dev.kotoba.launcher.next
export KOTOBA_KEY_ALIAS=androiddebugkey
export KOTOBA_STORE_PASS=pass:android KOTOBA_KEY_PASS=pass:android
keytool -genkeypair -keystore "$KOTOBA_KEYSTORE" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10 -dname 'CN=Hikoboshi Ticket QA' >/dev/null
python3 - <<'PY'
from pathlib import Path
import re
p=Path('app/build.gradle')
s=p.read_text()
s,n=re.subn(r'(?m)^(\s*versionCode\s+)\d+\s*$',r'\g<1>43',s); assert n==1
s,n=re.subn(r'(?m)^(\s*versionName\s+)"[^"]+"\s*$',r'\g<1>"0.2.41"',s); assert n==1
p.write_text(s)
p=Path('app/src/main/assets/whats-new.txt')
p.write_text('0.2.41\nLocal offline updater recreation fixture only. Do not distribute.\n')
p=Path('app/src/main/AndroidManifest.xml')
s=p.read_text()
assert s.count('<application ')==1 and 'android:debuggable' not in s
p.write_text(s.replace('<application ', '<application android:debuggable="true" '))
p=Path('app/src/main/java/dev/kotoba/launcher/OfficialUpdates.java')
s=p.read_text()
old='return context.getPackageManager().getPackageInfo(context.getPackageName(), SIGNING);'
assert s.count(old)==1
p.write_text(s.replace(old, '''// QA checkout only: no official private signing key. PackageManager still verifies both archives.
    PackageInfo baseline = archiveInfo(context, new File(context.getFilesDir(), "qa-official-installed.apk"));
    if (!isOfficial(baseline) || baseline.getLongVersionCode() != 43
        || !"0.2.41".equals(baseline.versionName)) throw new PackageManager.NameNotFoundException("Missing verified QA baseline");
    return baseline;'''))
PY
./build-apk.sh
apk="$PWD/build/direct/kotoba-next.apk"
"$tools/apksigner" verify --print-certs "$apk" | grep 'certificate SHA-256 digest:'
printf 'APP=%s\nOLD=%s\nFUTURE=%s\n' "$apk" "$old" "$future"
