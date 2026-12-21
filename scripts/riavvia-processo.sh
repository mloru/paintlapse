#!/usr/bin/env bash
# Uso: scripts/riavvia-processo.sh
# Simula la morte del processo: HOME, am kill, poi riavvia l'app.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
adb shell input keyevent KEYCODE_HOME
sleep 1
PRIMA="$(adb shell pidof "$PKG" || true)"
echo "PID prima: ${PRIMA:-nessuno}"
for _ in $(seq 1 20); do
  [ -z "$(adb shell pidof "$PKG" || true)" ] && break
  adb shell am kill "$PKG"
  sleep 0.5
done
DOPO="$(adb shell pidof "$PKG" || true)"
[ -z "$DOPO" ] || { echo "errore: il processo è ancora vivo (PID $DOPO)"; exit 1; }
echo "PID dopo la morte: nessuno"
out=$(adb shell am start -W -n "$PKG/.MainActivity" 2>&1) || { echo "errore: $out"; exit 1; }
if echo "$out" | grep -qi "error\|exception"; then echo "errore: $out"; exit 1; fi
echo "PID dopo il riavvio: $(adb shell pidof "$PKG" || echo nessuno)"
echo "processo ucciso e app riavviata"
