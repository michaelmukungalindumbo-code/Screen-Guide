#!/bin/bash
# Packs the source as the next version, on a branch of its own. GitHub then builds and tests it ("Build APK", about 3 minutes).
#   bash tools/new-version.sh <folder of the source> <version, like 0.187> <branch, like v187> "<title>"
# Nothing reaches a phone from here: people get a version only when its pull request is merged into main.
set -e
src=$(cd "$1" && pwd); ver=$2; branch=$3; title=$4; cd "$(dirname "$0")/.."
grep -q "versionName = \"$ver\"" "$src/app/build.gradle.kts" || { echo "versionName in app/build.gradle.kts is not $ver"; exit 1; }
git fetch -q origin main; [ "$(git branch --show-current)" = "$branch" ] || git checkout -q -B "$branch" origin/main
zip="$PWD/screenguide-src-v$ver.zip"; rm -f "$zip"; (cd "$src" && zip -qr "$zip" . -x 'app/build/*' 'build/*' '.gradle/*' '*/.gradle/*')
git add "$zip"; git commit -qm "$title"; git push -q -u origin "$branch"; echo "Pushed $(git rev-parse --short HEAD). Look at Actions, \"Build APK\"."
