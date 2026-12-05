#!/usr/bin/env bash
# Inspect signed APKs only. Does not use ADB, start an emulator, or install anything.
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "Usage: ANDROID_HOME=/path/to/sdk $0 <previous-standalone.apk> <candidate.apk>" >&2
  exit 2
fi

fail() { echo "$*" >&2; exit 1; }
absolute_file() {
  [[ -f "$1" && -r "$1" ]] || fail "APK is not readable: $1"
  case "$1" in /*) printf '%s\n' "$1";; *) printf '%s/%s\n' "$PWD" "$1";; esac
}

previous=$(absolute_file "$1")
candidate=$(absolute_file "$2")
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
build_tools=${ANDROID_BUILD_TOOLS:-${sdk:+$sdk/build-tools/35.0.0}}
for name in aapt apksigner zipalign; do
  [[ -n "$build_tools" && -x "$build_tools/$name" ]] ||
    fail "Set ANDROID_HOME to an SDK with Android Build Tools 35.0.0, or set ANDROID_BUILD_TOOLS."
done

identity() {
  local badging package
  badging=$("$build_tools/aapt" dump badging "$1") || fail "Cannot read APK manifest: $1"
  package=$(printf '%s\n' "$badging" | sed -n "s/^package: name='\([^']*\)' versionCode='\([0-9][0-9]*\)' versionName='\([^']*\)'.*/\1 \2 \3/p")
  [[ -n "$package" ]] || fail "APK is missing version or package metadata: $1"
  printf '%s\n' "$package"
}

signers() {
  local verified certs
  verified=$("$build_tools/apksigner" verify --print-certs "$1") ||
    fail "Invalid APK signature: $1"
  certs=$(printf '%s\n' "$verified" | sed -n 's/^Signer #[0-9][0-9]* certificate SHA-256 digest: //p' | LC_ALL=C sort)
  [[ -n "$certs" ]] || fail "No signing certificate reported: $1"
  printf '%s\n' "$certs"
}

read -r previous_id previous_code previous_name <<<"$(identity "$previous")"
read -r candidate_id candidate_code candidate_name <<<"$(identity "$candidate")"
[[ "$previous_id" == dev.kotoba.launcher.next && "$candidate_id" == "$previous_id" ]] ||
  fail "The APKs do not both use the Hikoboshi standalone package."
(( 10#$candidate_code > 10#$previous_code )) ||
  fail "The candidate version code must be higher than the installed version code."
previous_signers=$(signers "$previous")
candidate_signers=$(signers "$candidate")
[[ "$previous_signers" == "$candidate_signers" ]] ||
  fail "Signing certificates differ; this candidate cannot replace the previous APK in place."
"$build_tools/zipalign" -c 4 "$candidate" || fail "The candidate APK is not aligned."
notes=$(unzip -p "$candidate" assets/whats-new.txt) || fail "The candidate has no packaged patch notes."
[[ "$notes" == "$candidate_name"$'\n'* ]] || fail "The patch notes header does not match $candidate_name."
body=${notes#*$'\n'}
[[ "$body" == *[![:space:]]* && ${#body} -le 3000 ]] ||
  fail "The candidate patch notes must be nonempty and no longer than 3000 characters."

printf 'Verified package, signer, alignment, and patch notes for %s → %s (version codes %s → %s).\n' \
  "$previous_name" "$candidate_name" "$previous_code" "$candidate_code"
printf 'Static checks only; nothing was installed or launched.\n'
