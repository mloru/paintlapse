#!/usr/bin/env bash
# Uso: scripts/emulatore.sh [stop]
# Avvia (se serve) l'AVD Samsung_Galaxy_A25 senza finestra e attende il boot.
# Con "stop" lo spegne. Log: verifiche/emulatore.log
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"

serial() { adb devices | awk '/^emulator-.*\tdevice$/ {print $1; exit}'; }

if [ "${1:-}" = "stop" ]; then
  adb emu kill >/dev/null 2>&1 || true
  echo "emulatore spento"; exit 0
fi

S="$(serial || true)"
if [ -z "$S" ]; then
  mkdir -p "$ROOT/verifiche"
  nohup emulator -avd Samsung_Galaxy_A25 -no-window -no-audio -no-boot-anim \
    >"$ROOT/verifiche/emulatore.log" 2>&1 &
  disown
  for _ in $(seq 1 180); do S="$(serial || true)"; [ -n "$S" ] && break; sleep 1; done
  [ -n "$S" ] || { echo "errore: emulatore non collegato; vedi verifiche/emulatore.log"; tail -n 10 "$ROOT/verifiche/emulatore.log"; exit 1; }
fi
ok=0
for _ in $(seq 1 180); do
  [ "$(adb -s "$S" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { ok=1; break; }
  sleep 1
done
[ $ok = 1 ] || { echo "errore: boot non completato in 180 s"; exit 1; }
adb -s "$S" shell input keyevent 82 >/dev/null
adb -s "$S" shell wm dismiss-keyguard >/dev/null 2>&1 || true
echo "emulatore pronto: $S"
