#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/../.."
version="$(sed -nE 's/^mochi[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' gradle/libs.versions.toml)"
revision=ab16d1a2b8e2c348c0196e7762ce9e39e2694ad3
source="${1:-https://github.com/feice11/mochi-compose.git}"
checkout="$(mktemp -d)"

git -C "$checkout" init -q
git -C "$checkout" fetch --depth 1 "$source" "$revision"
git -C "$checkout" checkout --detach FETCH_HEAD
printf 'Mochi candidate: revision=%s version=%s checkout=%s\n' "$revision" "$version" "$checkout"
python3 .github/scripts/test-patch-mochi.py "$checkout"
python3 .github/scripts/patch-mochi.py "$checkout"
"$checkout/gradlew" -p "$checkout" \
    :mochi-compose:publishToMavenLocal :mochi-ios:publishToMavenLocal :mochi-icons:publishToMavenLocal \
    :mochi-nothing:publishToMavenLocal \
    -PVERSION_NAME="$version" --stacktrace
