#!/bin/bash
# Takes the pictures of a "Screens on a small phone" run out of its log.
#   bash tools/pictures.sh <run number> <folder>
# words-*.png are text files (what the robot saw); a line with "!!" is a fault.
set -e
mkdir -p "$2"; job=$(gh api "repos/{owner}/{repo}/actions/runs/$1/jobs" --jq '.jobs[0].id'); gh api "repos/{owner}/{repo}/actions/jobs/$job/logs" > "$2/log.txt"
python3 - "$2" <<'P'
import sys, re, base64, collections
d = sys.argv[1]; parts = collections.OrderedDict()
for line in open(d + '/log.txt'):
    m = re.search(r'SHOT (\S+\.png) (\S+)', line)
    if m and '$n' not in line and '/' not in m[1]: parts.setdefault(m[1], []).append(m[2])
for name, p in parts.items(): open(d + '/' + name, 'wb').write(base64.b64decode(''.join(p)))
print(len(parts), 'pictures in', d)
P
grep -A3 'FAILED' "$2/log.txt" | sed 's/^[^ ]*Z //' | cut -c1-600 | head -40
