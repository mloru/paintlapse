#!/usr/bin/env bash
# Uso: scripts/riavvia-processo.sh
# Simula la morte del processo: HOME, am kill, poi riavvia l'app.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
adb shell input keyevent KEYCODE_HOME
sleep 1
adb shell am kill "$PKG"
out=$(adb shell am start -W -n "$PKG/.MainActivity" 2>&1) || { echo "errore: $out"; exit 1; }
if echo "$out" | grep -qi "error\|exception"; then echo "errore: $out"; exit 1; fi
echo "processo ucciso e app riavviata"
