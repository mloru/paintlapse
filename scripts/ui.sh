#!/usr/bin/env bash
# Uso: scripts/ui.sh
# Elenca i nodi UI con testo o descrizione: "testo | content-desc | bounds" (per adb shell input tap).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || { echo "errore: uiautomator dump fallito"; exit 1; }
adb exec-out cat /sdcard/ui.xml | python3 -I -c '
import sys, xml.etree.ElementTree as ET
for n in ET.fromstring(sys.stdin.read()).iter("node"):
    t, d, b = n.get("text",""), n.get("content-desc",""), n.get("bounds","")
    if t or d: print(f"{t} | {d} | {b}")
'
