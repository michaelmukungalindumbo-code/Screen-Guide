#!/bin/bash
# release.sh "<what is new, one line in plain English>" : puts the version that build.sh made and that passed on the test phone (phone.sh) on Ngeya's public page.
# Ngeya 0.11 and newer find it there: menu, Check for updates. The owner agreed to this for every tested version on 31 December 2026; tell him each time what it is.
new=${1:?say in one line what is new}; R=michaelmukungalindumbo-code/Screen-Guide; cd "$(dirname "$0")/.." || exit 1; sha=$(cat /tmp/tapthere-sha) || exit 1
v=$(sed -n 's/.*applicationId = "zm.tapthere".*versionName = "\([0-9.]*\)".*/\1/p' tapthere/app/build.gradle.kts); [ -n "$v" ] || { echo "no version"; exit 1; }
git cat-file -e "$sha" 2>/dev/null || git fetch -q --depth=1 origin "$sha" || exit 1
git tag -a "ngeya-v$v" "$sha" -m "$new" && git push -q origin "refs/tags/ngeya-v$v" 2>&1 | grep -v '^remote:'
for i in $(seq 1 24); do sleep 10; r=$(gh api "repos/$R/actions/runs?head_sha=$sha&per_page=30" --jq '[.workflow_runs[]|select(.name=="Ngeya test version")][0]|"\(.id) \(.status) \(.conclusion)"' 2>/dev/null); case "$r" in *" completed "*) break;; esac; done
echo "put out $v: $r"; gh api "repos/$R/releases/tags/ngeya" --jq '"pre-release: \(.prerelease)", (.assets[]|"\(.name) \(.size) \(.updated_at) \(.browser_download_url)")'
echo "ScreenGuide's latest is still: $(gh api repos/$R/releases/latest --jq .tag_name)"
