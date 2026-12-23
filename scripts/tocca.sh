#!/usr/bin/env bash
# Uso: scripts/tocca.sh "testo"
# Trova il nodo con quel testo o content-desc e tocca il centro dei suoi bounds. Preferenze: nodo cliccabile
# (o con antenato cliccabile, di cui si usano i bounds) con corrispondenza esatta, poi parziale; solo dopo i nodi non cliccabili.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
[ $# -eq 1 ] || { echo "uso: tocca.sh \"testo\""; exit 2; }
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || { echo "errore: uiautomator dump fallito"; exit 1; }
xy=$(adb exec-out cat /sdcard/ui.xml | python3 -I -c '
import sys, re, xml.etree.ElementTree as ET
q = sys.argv[1]
radice = ET.fromstring(sys.stdin.read())
padre = {f: p for p in radice.iter() for f in p}
nodi = list(radice.iter("node"))
def cliccabile(n):
    # il nodo stesso o il più vicino antenato cliccabile (il testo di un FAB/bottone Compose sta spesso in un figlio)
    while n is not None:
        if n.get("clickable") == "true":
            return n
        n = padre.get(n)
def centro(n):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
    if m:
        a, b, c, d = map(int, m.groups())
        return f"{(a+c)//2} {(b+d)//2}"
def cerca(ok, solo_cliccabili):
    for n in nodi:
        if ok(n.get("text", "")) or ok(n.get("content-desc", "")):
            t = cliccabile(n) if solo_cliccabili else n
            if t is not None and centro(t):
                return centro(t)
# ordine: esatto cliccabile, parziale cliccabile, esatto qualsiasi, parziale qualsiasi
esatto = lambda s: s == q
parziale = lambda s: bool(s) and q.lower() in s.lower()
r = cerca(esatto, True) or cerca(parziale, True) or cerca(esatto, False) or cerca(parziale, False)
print(r or "")
' "$1")
[ -n "$xy" ] || { echo "errore: nessun nodo con testo/content-desc \"$1\""; exit 1; }
adb shell input tap $xy
echo "tap su \"$1\" ($xy)"
