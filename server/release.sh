#!/usr/bin/env bash
# Publish the server as server-vX.Y.Z. Commit and push first.  ./release.sh notes.md
set -euo pipefail
cd "$(dirname "$0")"
NOTES=${1:?usage: ./release.sh notes.md}
NOTES=$(realpath "$NOTES" 2>/dev/null || echo "$OLDPWD/$NOTES")
version=$(sed -n 's/^VERSION = "\(.*\)"/\1/p' cowsync.py)
[[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "bad VERSION" >&2; exit 1; }
[ -z "$(git status --porcelain --untracked-files=no)" ] || { echo "commit first" >&2; exit 1; }
git fetch -q origin
sha=$(git rev-parse HEAD)
[ "$sha" = "$(git rev-parse origin/main)" ] || { echo "push main first" >&2; exit 1; }
python3 -B -m unittest -q test_cowsync
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
tar -czf "$dir/cowsync-$version.tar.gz" cowsync.py cowsync.service nginx.conf.example README.md
# Never "latest": the app looks there for its own updates.
gh release create "server-v$version" "$dir/cowsync-$version.tar.gz" --target "$sha" --latest=false \
  --title "Sync server $version" --notes-file "$NOTES"
