#!/usr/bin/env bash
# Uso: scripts/worker-aggiornamento.sh stato | esegui [-f] [secondi]     (solo dispositivi di sviluppo)
#   stato        job dell'app in jobscheduler: id, scadenza/periodo, vincoli richiesti e non soddisfatti
#                (nessun job = build release, oppure pianificazione non ancora fatta)
#   esegui [-f]  avvia il job subito (senza -f rispetta i vincoli di rete), attende i secondi indicati
#                (default 8) e stampa le righe PaintLapseUpdate prodotte e la versione installata
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
uso() { sed -n '2,6p' "$0"; exit 2; }
[ $# -ge 1 ] || uso
# Blocchi "JOB #uXXXX/ID" dell'app: stampa id e righe utili.
job_app() {
  adb shell dumpsys jobscheduler | tr -d '\r' | awk -v pkg="$PKG" '
    /^  JOB #/ { inblk = ($0 ~ pkg "/"); if (inblk) { split($2, a, "/"); sub(/:$/, "", a[2]); print "job " a[2] } next }
    inblk && /PERIODIC:|Requires:|Required constraints:|Unsatisfied constraints:|Backoff:/ { sub(/^ +/, "  "); print }'
}
case "$1" in
  stato)
    out="$(job_app)"
    [ -n "$out" ] && echo "$out" || echo "nessun job di $PKG" ;;
  esegui)
    shift
    solo_dispositivi_sviluppo "avviare il job di aggiornamento"
    F=""; S=8
    for a in "$@"; do case "$a" in -f) F="-f" ;; [0-9]*) S="$a" ;; *) uso ;; esac; done
    ID="$(job_app | sed -n 's/^job //p' | head -n1)"
    [ -n "$ID" ] || { echo "errore: nessun job di $PKG da avviare"; exit 1; }
    adb logcat -c
    adb shell cmd jobscheduler run $F -u 0 "$PKG" "$ID" | tr -d '\r'
    sleep "$S"
    adb logcat -d -s PaintLapseUpdate | grep -v '^---' | sed 's/^[0-9-]* [0-9:.]* *[0-9]* *[0-9]* //' || true
    "$ROOT/scripts/versione-app.sh" ;;
  *) uso ;;
esac
