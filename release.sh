#!/usr/bin/env bash
# Release the version in app/build.gradle.kts. Commit and push first.
#   ./release.sh notes.md          publish vX.Y.Z as the latest full release
#   DRY=1 ./release.sh notes.md    build, sign and check, publish nothing
set -euo pipefail
cd "$(dirname "$0")"
NOTES=${1:?usage: ./release.sh notes.md}
# .release-props (not in git) holds the path to a properties file with the RELEASE_* signing settings.
PROPS=${PROPS:-$(cat .release-props)}
BT=${BT:-$HOME/Android/Sdk/build-tools/35.0.0}
CERT=ff739cf565d8
die() { echo "release: $*" >&2; exit 1; }

[ -s "$NOTES" ] || die "no release notes in $NOTES"
version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
code=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)
[[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "version '$version' must be X.Y.Z (no betas)"
[ -z "$(git status --porcelain --untracked-files=no)" ] || die "commit your changes first"
git fetch -q --tags origin
sha=$(git rev-parse HEAD)
[ "$sha" = "$(git rev-parse origin/main)" ] || die "push main first"
if [ -z "${DRY:-}" ]; then
  ! git rev-parse -q --verify "refs/tags/v$version" >/dev/null || die "v$version already exists; bump versionName and versionCode"
  last=$(git tag -l 'v*' --sort=-v:refname | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | head -1)
  lastcode=$(git show "$last:app/build.gradle.kts" | sed -n 's/.*versionCode = \([0-9]*\).*/\1/p')
  [ "$code" -gt "$lastcode" ] || die "versionCode $code must be above $lastcode, or phones won't update"
fi

run=$(gh run list --commit "$sha" --workflow build.yml --json databaseId -q '.[0].databaseId')
[ -n "$run" ] || die "no CI run for this commit yet; try again in a minute"
gh run watch "$run" --exit-status >/dev/null || die "CI failed"
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
gh run download "$run" -n cattle-records-unsigned -D "$dir"

get() { grep "^$1=" "$PROPS" | head -1 | cut -d= -f2-; }
ks=$(get RELEASE_STORE_FILE)
[[ $ks = /* ]] || ks=$(dirname "$PROPS")/app/$ks
apk=$dir/cattle-records-$version.apk
SP=$(get RELEASE_STORE_PASSWORD) KP=$(get RELEASE_KEY_PASSWORD)
SP="$SP" KP="${KP:-$SP}" "$BT/apksigner" sign --ks "$ks" --ks-key-alias "$(get RELEASE_KEY_ALIAS)" \
  --ks-pass env:SP --key-pass env:KP --out "$apk" "$dir/app-release-unsigned.apk"
"$BT/apksigner" verify --print-certs "$apk" 2>/dev/null | grep -qi "SHA-256 digest: $CERT" || die "wrong signing key"
badge=$("$BT/aapt2" dump badging "$apk")
grep -q "versionCode='$code' versionName='$version'" <<<"$badge" || die "APK version does not match"
echo "signed and checked: $version ($code)"

[ -z "${DRY:-}" ] || { echo "dry run: nothing published"; exit 0; }
gh release create "v$version" "$apk" --target "$sha" --latest --title "Cow Records $version" --notes-file "$NOTES"
