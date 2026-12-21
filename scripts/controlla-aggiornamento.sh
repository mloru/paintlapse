#!/usr/bin/env bash
# Uso: scripts/controlla-aggiornamento.sh [secondi]    (solo build staging installata)
# Apre DebugUpdateActivity, preme «Controlla», attende (default 6 s) e stampa lo stato mostrato,
# le righe del log PaintLapseUpdate e la versione installata. Non conferma il dialogo di installazione.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
S="${1:-6}"
solo_dispositivi_sviluppo "usare l'attività di aggiornamento di prova"
adb logcat -c
adb shell am start -n "$PKG/.update.DebugUpdateActivity" >/dev/null
sleep 2
"$ROOT/scripts/tocca.sh" "Controlla" >/dev/null
sleep "$S"
echo "UI: $("$ROOT/scripts/ui.sh" | grep -m1 '^Stato:' | cut -d'|' -f1 || echo '(attività non in primo piano)')"
adb logcat -d -s PaintLapseUpdate | grep -v '^---' | sed 's/^[0-9-]* [0-9:.]* *[0-9]* *[0-9]* //' || true
"$ROOT/scripts/versione-app.sh"
