#!/usr/bin/env bash
# Uso: scripts/fotocamera.sh [libera|uso]
# Stato della fotocamera da dumpsys media.camera: "libera" oppure "in uso: <pacchetto>".
# Con un argomento attende fino a 8 s che lo stato diventi quello richiesto (exit 1 se non succede):
# dopo HOME CameraX chiude la camera con 2-3 s di ritardo.
# Usa il log eventi del camera service: per ogni dispositivo conta l'ultimo evento (CONNECT = in uso).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
ATTESO="${1:-}"
case "$ATTESO" in ""|libera|uso) ;; *) echo "uso: fotocamera.sh [libera|uso]"; exit 2;; esac
stato() {
  local out uso
  out="$(adb shell dumpsys media.camera 2>&1)" || { echo "errore: $out"; exit 1; }
  # Il log è dal più recente: la prima riga CONNECT/DISCONNECT di ogni device è il suo stato attuale.
  uso="$(echo "$out" | grep -E ' : (CONNECT|DISCONNECT) device ' \
    | awk '{ d=$6; if (!(d in v)) { v[d]=1; if ($4=="CONNECT") print $10 } }' | sort -u | paste -sd, | sed 's/,/, /g' || true)"
  if [ -n "$uso" ]; then echo "in uso: $uso"; else echo "libera"; fi
}
S="$(stato)"
if [ -n "$ATTESO" ]; then
  for _ in $(seq 1 16); do
    case "$ATTESO:$S" in libera:libera|uso:"in uso"*) break;; esac
    sleep 0.5; S="$(stato)"
  done
  case "$ATTESO:$S" in libera:libera|uso:"in uso"*) ;; *) echo "$S (atteso: $ATTESO)"; exit 1;; esac
fi
echo "$S"
