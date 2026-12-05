#!/usr/bin/env bash
# Run only on a disposable Android emulator; this test temporarily changes the default Home app.
set -euo pipefail
cd "$(dirname "$0")/.."
APK="${1:-build/direct/kotoba-debug.apk}"
OUT="${2:-build/smoke}"
mkdir -p "$OUT"
PKG=dev.kotoba.launcher
TARGET="$PKG/.MainActivity"
ADB="${ADB:-adb}"
d(){ "$ADB" -e "$@"; }
shell(){ d shell "$@"; }
dump(){
  local name="$1"
  for attempt in 1 2 3; do
    shell uiautomator dump /sdcard/kotoba-smoke.xml >/dev/null &&
      d pull /sdcard/kotoba-smoke.xml "$OUT/$name.xml" >/dev/null 2>&1 &&
      [ -s "$OUT/$name.xml" ] && return
    sleep 1
  done
  echo "Could not obtain Android hierarchy for $name" >&2
  exit 1
}
tap(){
  local snapshot="$1" label="$2" xy
  xy=$(python3 - "$OUT/$snapshot.xml" "$label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path,label=sys.argv[1:]
for node in ET.parse(path).getroot().iter('node'):
    if label in (node.get('text'),node.get('content-desc')):
        x1,y1,x2,y2=map(int,re.findall(r'\d+',node.get('bounds')))
        if x1<x2 and y1<y2:
            print((x1+x2)//2,(y1+y2)//2)
            break
else:
    raise SystemExit(f'Missing visible control: {label}')
PY
)
  # shellcheck disable=SC2086
  shell input tap $xy
  sleep 1
}
expect(){
  grep -Fq "$2" "$OUT/$1.xml" || { echo "Expected $2 in $1" >&2; exit 1; }
}
screen(){ d exec-out screencap -p >"$OUT/$1.png"; }
open(){ shell am start -W -n "$TARGET"; sleep 2; }
ruby_home(){
  shell wm size 720x1560
  shell wm density 320
  shell settings put system font_scale 1.0
}

original=$(shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1 | tr -d '\r')
cleanup(){
  if [[ "$original" == */* && "$original" != "$TARGET" ]]; then
    shell cmd package set-home-activity "$original" >/dev/null 2>&1 || true
  fi
  shell wm size reset >/dev/null 2>&1 || true
  shell wm density reset >/dev/null 2>&1 || true
  shell settings put system font_scale 1.0 >/dev/null 2>&1 || true
}
trap cleanup EXIT
[[ "$(shell getprop sys.boot_completed | tr -d '\r')" == 1 ]] || { echo "Emulator not ready"; exit 1; }
d install --no-streaming -r "$APK"
shell input keyevent 82
shell pm clear "$PKG"
shell logcat -c
ruby_home
open
dump home; screen home
expect home "検索 · Search"
expect home "再生 · Set up playback"
expect home "ホーム · Home"
tap home "現地・東京の切替 · Switch local or Tokyo time"
dump tokyo; expect tokyo "東京"
tap tokyo "現地・東京の切替 · Switch local or Tokyo time"
dump local; expect local "地元"
tap local "検索 · Search"
dump search; expect search "アプリ・言葉・設定"
shell input text volcano
sleep 8
dump dictionary; screen dictionary
expect dictionary "火山"
tap dictionary "保存 · Save word"
shell input keyevent 4
dump saved-search; screen lookup-saved
tap saved-search "ことば · Saved words"
dump vocab; expect vocab "火山"
tap vocab "ホーム · Home"
dump after-home
tap after-home "メモ · Notes"
dump notes; expect notes "ここに書く"
tap notes "ここに書く"
shell input text Kotoba%spersistence
sleep 2
shell input keyevent 4
shell am force-stop "$PKG"
open; dump restart
tap restart "メモ · Notes"
dump restored; expect restored "Kotoba persistence"
shell input keyevent 4
shell input keyevent 4
dump before-apps
tap before-apps "アプリ · Apps"
dump apps; expect apps "編集"
screen apps
shell cmd package set-home-activity "$TARGET"
shell input keyevent 3
sleep 2
shell dumpsys activity activities >"$OUT/default-home.txt"
grep -qE 'topResumedActivity.*dev.kotoba.launcher|mResumedActivity.*dev.kotoba.launcher' "$OUT/default-home.txt"
shell input swipe 360 380 360 705 420
sleep 2
dump swiped; expect swiped "アプリ・言葉・設定"
shell input keyevent 4
shell input keyevent 3
shell wm size 640x1280
shell settings put system font_scale 1.25
sleep 3
dump compact; screen compact
expect compact "検索 · Search"
expect compact "アプリ · Apps"
shell logcat -d -b crash >"$OUT/crashes.log"
if grep -q 'Process: dev.kotoba.launcher' "$OUT/crashes.log";then
  cat "$OUT/crashes.log";exit 1
fi
echo "Android smoke suite passed."
