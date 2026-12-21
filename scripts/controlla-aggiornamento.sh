#!/usr/bin/env bash
# Uso: scripts/controlla-aggiornamento.sh [secondi]    (dispositivi di sviluppo; app già installata)
# Dall'app: ⋮ («Altre opzioni») → «Aggiornamenti» → «Controlla ora»; attende (default 6 s) e stampa i testi
# della schermata (esito), le righe del log PaintLapseUpdate e la versione installata.
# Non conferma il dialogo di installazione del sistema (usa `tocca.sh "Update"`).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
S="${1:-6}"
solo_dispositivi_sviluppo "usare la schermata Aggiornamenti dell'app"
adb logcat -c
avvia_app >/dev/null
sleep 2
if [ -z "$("$ROOT/scripts/ui.sh" | grep -m1 'Controlla ora')" ]; then
  "$ROOT/scripts/tocca.sh" "Altre opzioni" >/dev/null
  sleep 1
  "$ROOT/scripts/tocca.sh" "Aggiornamenti" >/dev/null
  sleep 1
fi
"$ROOT/scripts/tocca.sh" "Controlla ora" >/dev/null
sleep "$S"
echo "UI:"
"$ROOT/scripts/ui.sh" | cut -d'|' -f1 | grep -v '^ *$' | sed 's/^/  /' || true
adb logcat -d -s PaintLapseUpdate | grep -v '^---' | sed 's/^[0-9-]* [0-9:.]* *[0-9]* *[0-9]* //' || true
"$ROOT/scripts/versione-app.sh"
