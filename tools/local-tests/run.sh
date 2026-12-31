#!/bin/bash
# Tests the offline tasks on any computer with Java 17 and Gradle, without Android and without internet (about 30 seconds).
#   bash tools/local-tests/run.sh <folder of the unzipped source>              all of them
#   bash tools/local-tests/run.sh <folder of the unzipped source> FuzzTest     only this one, and every page it could not follow
# It uses the Kotlin compiler that comes with Gradle: set GRADLE_LIB when Gradle is somewhere else.
here=$(cd "$(dirname "$0")" && pwd); src=$(cd "${1:?folder of the unzipped source}" && pwd) || exit 1; shift
L=${GRADLE_LIB:-$(ls -d /opt/gradle*/lib 2>/dev/null | head -1)}; [ -d "$L" ] || { echo "Gradle not found: set GRADLE_LIB"; exit 1; }
S=$src/app/src/main/java/zm/screenguide; T=$src/app/src/test/java/zm/screenguide; out=$(mktemp -d); std=$(ls "$L"/kotlin-stdlib-[0-9]*.jar | head -1); ju=$(ls "$L"/junit-4*.jar | head -1):$(ls "$L"/hamcrest-core-*.jar | head -1)
comp=$(ls "$L"/kotlin-*.jar "$L"/kotlinx-*.jar "$L"/annotations-*.jar "$L"/trove4j-*.jar "$L"/plugins/kotlinx-*.jar 2>/dev/null | tr '\n' ':')
kt() { o=$1; cp=$2; shift 2; java -Xmx1500m -cp "$comp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -jvm-target 17 -d "$o" -cp "$std:$ju:$cp" "$@" 2>&1 | grep "error:"; }
mkdir -p "$out/main" "$out/test"
kt "$out/main" "" "$here"/stub/*.kt "$S"/{Roads,RoadsMore,Pages,PhoneCheck,ScreenWords,Match,StepNav,Ahead,Tidy,Shade,Numbers}.kt && exit 1
kt "$out/test" "$out/main" "$T"/{RoadsTest,RoadsMoreTest,AheadTest,SearchTest,FuzzTest}.kt && exit 1
cd "$src" || exit 1; bad=0
for t in ${@:-RoadsTest RoadsMoreTest AheadTest SearchTest FuzzTest}; do
  java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$out/test:$out/main:$std:$ju" org.junit.runner.JUnitCore zm.screenguide.$t > "$out/$t.txt" 2>&1 || bad=1
  if [ -n "$1" ]; then cat "$out/$t.txt"; else echo "$t: $(grep -m1 '^OK\|^Tests run' "$out/$t.txt")"; grep -A3 '^[0-9]*) ' "$out/$t.txt" | cut -c1-600; fi
done; exit $bad
