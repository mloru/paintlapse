#!/usr/bin/env bash
# Uso: scripts/installa.sh debug|release|staging [--senza-avvio]
# Installa l'APK già compilato (non ricompila), avvia l'app, mostra eventuali crash.
# --senza-avvio: installa soltanto (per impostare permessi prima del primo avvio).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
V="${1:-}"; [ "$V" = debug ] || [ "$V" = release ] || [ "$V" = staging ] || { echo "uso: installa.sh debug|release|staging"; exit 2; }
APK="$(find "$ROOT/app/build/outputs/apk/$V" -name '*.apk' 2>/dev/null | head -n1)"
[ -n "$APK" ] || { echo "errore: nessun APK $V (compila prima: scripts/verifica.sh assemble${V^})"; exit 1; }
solo_dispositivi_sviluppo "installare l'APK $V"
OUT="$(adb install -r "$APK" 2>&1 || true)"
if echo "$OUT" | grep -q INSTALL_FAILED_UPDATE_INCOMPATIBLE; then
  solo_emulatore "disinstallare per cambio firma"
  echo "ATTENZIONE: firma diversa, disinstallo: i dati dell'app sull'emulatore si perdono"
  adb uninstall "$PKG" >/dev/null
  OUT="$(adb install "$APK" 2>&1 || true)"
fi
if echo "$OUT" | grep -q INSTALL_FAILED_VERSION_DOWNGRADE; then
  solo_emulatore "disinstallare per downgrade di versionCode (staging su release o viceversa)"
  echo "ATTENZIONE: versionCode più basso di quello installato, disinstallo: i dati dell'app sull'emulatore si perdono"
  adb uninstall "$PKG" >/dev/null
  OUT="$(adb install "$APK" 2>&1 || true)"
fi
echo "$OUT" | grep -q Success || { echo "errore installazione:"; echo "$OUT" | tail -n 5; exit 1; }
[ "${2:-}" != --senza-avvio ] || { echo "installato ($V), non avviato"; exit 0; }
adb logcat -c
avvia_app >/dev/null
sleep 3
CR="$(adb logcat -d | grep -E 'AndroidRuntime|FATAL' | head -n 30 || true)"
if [ -n "$CR" ]; then echo "$CR"; exit 1; fi
echo "avvio OK ($V)"
