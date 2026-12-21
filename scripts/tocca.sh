#!/usr/bin/env bash
# Uso: scripts/tocca.sh "testo"
# Trova il nodo con quel testo o content-desc (esatto, poi parziale) e tocca il centro dei suoi bounds.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
[ $# -eq 1 ] || { echo "uso: tocca.sh \"testo\""; exit 2; }
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || { echo "errore: uiautomator dump fallito"; exit 1; }
xy=$(adb exec-out cat /sdcard/ui.xml | python3 -I -c '
import sys, re, xml.etree.ElementTree as ET
q = sys.argv[1]
nodi = list(ET.fromstring(sys.stdin.read()).iter("node"))
def cerca(ok):
    for n in nodi:
        if ok(n.get("text", "")) or ok(n.get("content-desc", "")):
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
            if m:
                a, b, c, d = map(int, m.groups())
                return f"{(a+c)//2} {(b+d)//2}"
r = cerca(lambda s: s == q) or cerca(lambda s: s and q.lower() in s.lower())
print(r or "")
' "$1")
[ -n "$xy" ] || { echo "errore: nessun nodo con testo/content-desc \"$1\""; exit 1; }
adb shell input tap $xy
echo "tap su \"$1\" ($xy)"
