#!/usr/bin/env bash
# Uso: scripts/fotocamera.sh
# Stato della fotocamera da dumpsys media.camera: "libera" oppure "in uso: <pacchetto>".
# Usa il log eventi del camera service: per ogni dispositivo conta l'ultimo evento (CONNECT = in uso).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
OUT="$(adb shell dumpsys media.camera 2>&1)" || { echo "errore: $OUT"; exit 1; }
# Il log è dal più recente: la prima riga CONNECT/DISCONNECT di ogni device è il suo stato attuale.
USO="$(echo "$OUT" | grep -E ' : (CONNECT|DISCONNECT) device ' \
  | awk '{ d=$6; if (!(d in v)) { v[d]=1; if ($4=="CONNECT") print $10 } }' | sort -u | paste -sd, | sed 's/,/, /g' || true)"
if [ -n "$USO" ]; then echo "in uso: $USO"; else echo "libera"; fi
