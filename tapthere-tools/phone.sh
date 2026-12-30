#!/bin/bash
# phone.sh start | phone.sh wait <folder> : TapThere on GitHub's test phone (Android 11, 320x640), after build.sh.
# start: begins the run. wait: at most 9 minutes; run it again while it says "in_progress". Then the pictures and log.txt are in <folder>, and failures are printed. The whole run takes 10 to 15 minutes.
R=michaelmukungalindumbo-code/Screen-Guide; sha=$(cat /tmp/tapthere-sha) || exit 1
if [ "$1" = start ]; then gh workflow run screens.yml -R $R --ref tapthere; exit; fi
d=${2:?give a folder}; mkdir -p "$d"
for i in $(seq 1 35); do r=$(gh api "repos/$R/commits/$sha/check-runs" --jq '[.check_runs[]|select(.name=="screens")][0]|"\(.id) \(.status) \(.conclusion)"'); case "$r" in *completed*) break;; esac; sleep 15; done
echo "$sha $r"; case "$r" in *completed*) ;; *) exit;; esac
gh api repos/$R/actions/jobs/${r%% *}/logs > "$d/log.txt"
python3 - "$d" <<'P'
import sys, re, base64
d = sys.argv[1]; m = {}
for l in open(d + '/log.txt', errors='replace'):
    x = re.search(r'SHOT (\S+\.png) (\S+)', l)
    if x and '$n' not in l: m.setdefault(x[1], []).append(x[2])
for n, p in m.items(): open(d + '/' + n.replace('/', '_'), 'wb').write(base64.b64decode(''.join(p)))
print(len(m), 'pictures:', ' '.join(m))
P
grep -v SHOT "$d/log.txt" | grep -A4 "FAILED .\[0m\|e: file\|What went wrong" | sed 's/^[^ ]*Z //' | cut -c1-900 | head -40; grep "tests on" "$d/log.txt" | cut -c30-120
