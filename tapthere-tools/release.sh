#!/bin/bash
# release.sh : puts the version that build.sh made and that passed on the test phone (phone.sh) on Ngeya's public page. Before building, say in one line of
# plain English in tapthere/whatsnew.txt what is new: Ngeya shows it. Ngeya 0.11 and newer find the version there: menu, Check for updates.
# The owner agreed to this for every tested version on 31 December 2026; tell him each time what it is.
R=michaelmukungalindumbo-code/Screen-Guide; cd "$(dirname "$0")/.." || exit 1; sha=$(cat /tmp/tapthere-sha) || exit 1
git cat-file -e "$sha" 2>/dev/null || git fetch -q --depth=1 origin "$sha" || exit 1
git push -q -f origin "$sha:refs/heads/ngeya-release" 2>&1 | grep -v '^remote:'   # tags cannot be pushed from a chat; the branch is thrown away each time, like tapthere
for i in $(seq 1 24); do sleep 10; r=$(gh api "repos/$R/actions/runs?head_sha=$sha&per_page=30" --jq '[.workflow_runs[]|select(.name=="Ngeya test version")][0]|"\(.id) \(.status) \(.conclusion)"' 2>/dev/null); case "$r" in *" completed "*) break;; esac; done
echo "put out: $r"; gh api "repos/$R/releases/tags/ngeya" --jq '"pre-release: \(.prerelease)", (.assets[]|"\(.name) \(.size) \(.updated_at) \(.browser_download_url)")'
echo "ScreenGuide's latest is still: $(gh api repos/$R/releases/latest --jq .tag_name)"
