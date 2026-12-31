#!/bin/bash
# The robot: it follows the offline tasks on GitHub's phone as a person does, and writes down every fault it sees.
#   bash tools/robot.sh <folder of the source> <branch, like robot1> [a1 a2 a3 b1 b2 b3 b4 c1]
# a1 phone, a2 settings, a3 apps, b1 to b4 teach a task and follow it, c1 mistakes. At most three or four groups in one run (the run may take 45 minutes).
# The branch is a throwaway: never merge it.
set -e
src=$(cd "$1" && pwd); branch=$2; shift 2; cd "$(dirname "$0")/.."; c=$(mktemp -d); cp -r "$src/." "$c"; T=$c/app/src/androidTest/java/zm/screenguide
for f in "$T"/*.kt; do [ "$(basename "$f")" = RobotTest.kt ] || sed -i 's/@Test /@org.junit.Ignore @Test /' "$f"; done
sed -i 's/@org.junit.Ignore([^)]*) @Test/@Test/' "$T/RobotTest.kt"
if [ $# -gt 0 ]; then sed -i 's/^    @Test fun/    @org.junit.Ignore @Test fun/' "$T/RobotTest.kt"; for k in "$@"; do sed -i "s/@org.junit.Ignore @Test fun $k/@Test fun $k/" "$T/RobotTest.kt"; done; fi
v=$(grep -o 'versionName = "0\.[0-9]*"' "$c/app/build.gradle.kts" | head -1 | grep -o '0\.[0-9]*')
bash tools/new-version.sh "$c" "$v" "$branch" "Robot on $v: ${*:-all}"
gh workflow run screens.yml --ref "$branch"; echo "Started. Afterwards: bash tools/pictures.sh <run number> <folder>, then: grep -n '!!' <folder>/words-*"
