#!/usr/bin/env bash
# Uso: scripts/worker-aggiornamento.sh stato | esegui [secondi]     (solo dispositivi di sviluppo)
#   stato     job dell'app in jobscheduler: id, vincoli richiesti e non soddisfatti (nessun job = build
#             release, o pianificazione non ancora fatta)
#   esegui    solo staging: lancia il worker una volta (DebugWorkerReceiver: stessi vincoli del job reale,
#             backoff 10 s; WorkManager non lascia anticipare il job periodico). Attende i secondi indicati
#             (default 8) e stampa le righe PaintLapseUpdate e la versione installata. Con rete a consumo
#             il worker non parte: nessuna riga e `stato` mostra CONNECTIVITY non soddisfatto.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
uso() { sed -n '2,8p' "$0"; exit 2; }
[ $# -ge 1 ] || uso
# Blocchi "JOB [namespace:]uXXXX/ID" dell'app (WorkManager usa il namespace androidx.work.systemjobscheduler):
# stampa "job <namespace|-> <id>" e le righe utili.
job_app() {
  adb shell dumpsys jobscheduler | tr -d '\r' | awk -v pkg="$PKG" '
    /^  [^ ]/ { inblk = 0 }
    /^  JOB / { hdr = $2; next }
    /^    Constraint history:/ { inblk = 0 }
    /^    Source:/ { inblk = ($0 ~ ("pkg=" pkg "$")); if (inblk) {
        ns = "-"; id = hdr; sub(/:$/, "", id)
        if (index(id, ":") > 0) { ns = id; sub(/:.*/, "", ns); sub(/^[^:]*:/, "", id) }
        sub(/^[^\/]*\//, "", id); print "job " ns " " id }; next }
    inblk && /PERIODIC:|Minimum latency|Network type:|Required constraints:|Unsatisfied constraints:|Backoff:/ {
      sub(/^ +/, "  "); sub(/NetworkRequest .*NOT_METERED/, "rete NOT_METERED", $0); sub(/&INTERNET.*/, "", $0); print }'
}
case "$1" in
  stato)
    out="$(job_app)"
    [ -n "$out" ] && echo "$out" || echo "nessun job di $PKG" ;;
  esegui)
    shift
    solo_dispositivi_sviluppo "avviare il worker di aggiornamento"
    S=8
    for a in "$@"; do case "$a" in [0-9]*) S="$a" ;; *) uso ;; esac; done
    adb logcat -c
    adb shell am broadcast -n "$PKG/.update.DebugWorkerReceiver" >/dev/null 2>&1 \
      || { echo "errore: ricevitore di prova assente (serve la build staging)"; exit 1; }
    sleep "$S"
    adb logcat -d -s PaintLapseUpdate | grep -v '^---' | sed 's/^[0-9-]* [0-9:.]* *[0-9]* *[0-9]* //' || true
    "$ROOT/scripts/versione-app.sh" ;;
  *) uso ;;
esac
