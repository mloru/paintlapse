#!/usr/bin/env bash
# Uso: scripts/rete.sh consumo|normale|stato     (solo emulatore)
#   consumo  spegne il wifi: resta la rete cellulare, a consumo (vincolo UNMETERED non soddisfatto)
#   normale  riaccende il wifi (rete non a consumo); da fare sempre a fine lavoro
#   stato    una riga: rete predefinita, trasporto e se è a consumo
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
stato() {
  local d id riga
  d="$(adb shell dumpsys connectivity | tr -d '\r')"
  id="$(sed -n 's/^Active default network: *//p' <<<"$d" | head -n1)"
  [ -n "$id" ] && [ "$id" != null ] || { echo "nessuna rete attiva"; return 0; }
  riga="$(grep -E "NetworkAgentInfo\{network\{$id\}" <<<"$d" | head -n1)"
  local tr=altro mt=a-consumo
  grep -q 'Transports: WIFI' <<<"$riga" && tr=wifi
  grep -q 'Transports: CELLULAR' <<<"$riga" && tr=cellulare
  grep -q 'NOT_METERED' <<<"$riga" && mt=non-a-consumo
  echo "rete $id: $tr, $mt"
}
[ $# -eq 1 ] || { sed -n '2,5p' "$0"; exit 2; }
case "$1" in
  stato) stato; exit 0 ;;
  consumo|normale)
    e_emulatore || { echo "RIFIUTATO: rete.sh funziona solo sull'emulatore" >&2; exit 3; }
    if [ "$1" = consumo ]; then adb shell svc wifi disable; else adb shell svc wifi enable; fi
    for _ in $(seq 1 20); do
      sleep 1; s="$(stato)"
      if [ "$1" = consumo ]; then [[ "$s" == *a-consumo* && "$s" != *non-a-consumo* ]] && break
      else [[ "$s" == *non-a-consumo* ]] && break; fi
    done
    echo "$s" ;;
  *) sed -n '2,5p' "$0"; exit 2 ;;
esac
