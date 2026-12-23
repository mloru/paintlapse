#!/usr/bin/env bash
# Uso: scripts/prova-aggiornamento.sh N [NN] [secondi]     (solo dispositivi di sviluppo)
# Pubblica in locale la build N (pubblica-locale.sh), riavvia l'app dal launcher, attende (default 8 s),
# salva lo screenshot in verifiche/NN/aggiornamento-N.png (NN default "05"), poi stampa i testi della
# schermata, il log PaintLapseUpdate e la versione installata. Il server resta attivo:
# a fine lavoro `scripts/pubblica-locale.sh stop`.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
[ $# -ge 1 ] || { sed -n '2,6p' "$0"; exit 2; }
N="$1"; NN="${2:-05}"; S="${3:-8}"
[[ "$N" =~ ^[0-9]+$ && "$S" =~ ^[0-9]+$ ]] || { sed -n '2,6p' "$0"; exit 2; }
solo_dispositivi_sviluppo "provare l'aggiornamento alla build $N"
"$ROOT/scripts/pubblica-locale.sh" "$N" | tail -n 1
adb shell am force-stop "$PKG"
adb logcat -c
avvia_app >/dev/null
sleep "$S"
"$ROOT/scripts/screenshot.sh" "$NN" "aggiornamento-$N" >/dev/null
echo "UI:"
"$ROOT/scripts/ui.sh" | cut -d'|' -f1 | grep -v '^ *$' | sed 's/^/  /' || true
adb logcat -d -s PaintLapseUpdate | grep -v '^---' | sed 's/^[0-9-]* [0-9:.]* *[0-9]* *[0-9]* //' || true
"$ROOT/scripts/versione-app.sh"
