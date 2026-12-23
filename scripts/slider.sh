#!/usr/bin/env bash
# Uso: scripts/slider.sh "descrizione" PERCENTUALE
# Tap alla posizione PERCENTUALE (0-100) dello slider il cui content-desc contiene "descrizione".
# I bounds del nodo coprono la traccia: l'approssimazione è di qualche punto percentuale (con steps, si aggancia al passo).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
[ $# -eq 2 ] || { echo "uso: slider.sh \"descrizione\" PERCENTUALE"; exit 2; }
[[ "$2" =~ ^[0-9]+$ ]] && [ "$2" -le 100 ] || { echo "errore: la percentuale va da 0 a 100"; exit 2; }
solo_dispositivi_sviluppo "tap su uno slider"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || { echo "errore: uiautomator dump fallito"; exit 1; }
xy=$(adb exec-out cat /sdcard/ui.xml | python3 -I -c '
import sys, re, xml.etree.ElementTree as ET
q, p = sys.argv[1].lower(), int(sys.argv[2])
for n in ET.fromstring(sys.stdin.read()).iter("node"):
    if q in n.get("content-desc", "").lower():
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
        if m:
            a, b, c, d = map(int, m.groups())
            # margine ~ raggio del cursore (12dp circa a 2.6 densità): evita i bordi
            marg = min(40, (c - a) // 10)
            print(f"{a + marg + (c - a - 2 * marg) * p // 100} {(b + d) // 2}")
            break
' "$1" "$2")
[ -n "$xy" ] || { echo "errore: nessun nodo con content-desc \"$1\""; exit 1; }
adb shell input tap $xy
echo "tap slider \"$1\" al $2% ($xy)"
