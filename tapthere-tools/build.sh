#!/bin/bash
# build.sh "<title>" : builds TapThere from the folder tapthere/ on GitHub. It never touches main.
# How: a copy of the source goes as the newest zip to the throwaway branch "tapthere", where "Build APK" runs the unit tests, the bug finder and the build. Takes 3 to 5 minutes.
# Prints the result and the download link for the owner. The build's words are in /tmp/tapthere-build.log
title=${1:?give a title}; R=michaelmukungalindumbo-code/Screen-Guide; here=$(cd "$(dirname "$0")" && pwd); root=$(cd "$here/.." && pwd)
LIVE=${LIVE:-liveHelp aNumberNeverLeavesThePhone theHelperSeesTheScreen bothCanSpeak typingToTheHelper theFirstRealHelper aWholeTask aPictureToWorkWith aWeakNetwork aButtonFoundLater aPageOfGoogles}   # ScreenGuide's phone tests of live help, run in TapThere too
work=$(mktemp -d); cp -r "$root/tapthere" "$work/app-src" || exit 1
grep -q '^whichApp=tapthere$' "$work/app-src/gradle.properties" || { echo "gradle.properties must say whichApp=tapthere"; exit 1; }
python3 "$here/only.py" "$work/app-src" $LIVE || exit 1
rm "$work/app-src/app/src/androidTest/java/zm/screenguide/AdsLibraryTest.kt" "$work/app-src/app/src/androidTest/java/zm/screenguide/SignInLibrariesTest.kt"   # they check ScreenGuide's Google libraries, which TapThere does not have
cd "$root" && git fetch -q origin main && git worktree add -q --detach "$work/tree" origin/main || exit 1
n=$(ls "$work/tree" | sed -n 's/^screenguide-src-v0\.\([0-9]*\)\.zip$/\1/p' | sort -n | tail -1); zip="$work/tree/screenguide-src-v0.$((n + 1)).zip"   # the workflows take the newest and the highest one
(cd "$work/app-src" && zip -qr "$zip" .) && cp "$here/ngeya-test-version.yml" "$work/tree/.github/workflows/" && cd "$work/tree" && git add -f "$zip" .github/workflows/ngeya-test-version.yml && git commit -qm "TapThere: $title (throwaway branch, never merged)

${TRAILER:-Co-Authored-By: Claude <noreply@anthropic.com>}" && git push -q -f origin HEAD:refs/heads/tapthere 2>&1 | grep -v '^remote:'
sha=$(git rev-parse HEAD); echo "$sha" > /tmp/tapthere-sha; cd "$root"; git worktree remove --force "$work/tree"; echo "commit $sha"
for i in $(seq 1 36); do r=$(gh api "repos/$R/actions/runs?head_sha=$sha&event=push" --jq '[.workflow_runs[]|select(.name=="Build APK")][0]|"\(.id) \(.status) \(.conclusion)"' 2>/dev/null); case "$r" in *" completed "*) break;; esac; sleep 15; done
echo "build $r"; id=${r%% *}; j=$(gh api repos/$R/actions/runs/$id/jobs --jq '.jobs[0].id'); gh api repos/$R/actions/jobs/$j/logs 2>/dev/null | sed 's/^[^ ]*Z //' > /tmp/tapthere-build.log
grep -E "^e: |tests completed|FAILED|BUILD SUCCESSFUL|BUILD FAILED|AssertionError|Error at" /tmp/tapthere-build.log | sort -u | head -20
a=$(gh api repos/$R/actions/runs/$id/artifacts --jq '[.artifacts[]|select(.name=="ScreenGuide-apk")][0].id'); [ -n "$a" ] && [ "$a" != null ] && echo "download (signed in to GitHub): https://github.com/$R/actions/runs/$id/artifacts/$a"
