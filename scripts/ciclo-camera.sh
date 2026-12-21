#!/usr/bin/env bash
# Uso: scripts/ciclo-camera.sh
# Prerequisito: app sulla schermata di scatto (fotocamera "in uso"; es. dopo aver toccato un quadro).
# Sequenza: rotazione 1/0, HOME, ritorno, morte del processo + riavvio, BACK. Una riga di esito per passo;
# exit 1 se un passo non dà lo stato atteso. Alla fine ripristina user_rotation=0.
set -uo pipefail
D="$(dirname "${BASH_SOURCE[0]}")"
source "$D/_comune.sh"
KO=0
stato() { "$D/fotocamera.sh" | sed 's/: .*//'; }
# aspetta (max ~8 s) che lo stato sia quello atteso
attendi() { local a="$1" s; for _ in $(seq 1 16); do s="$(stato)"; [ "$s" = "$a" ] && return 0; sleep 0.5; done; return 1; }
passo() { # descrizione, atteso
  if attendi "$2"; then echo "OK   $1 → $2"; else echo "FAIL $1 → atteso '$2', trovato '$(stato)'"; KO=1; fi
}
firma() { "$D/ui.sh" 2>/dev/null | cut -d'|' -f1 | sort | paste -sd'/'; }

passo "partenza" "in uso"
[ "$KO" = 0 ] || { echo "apri prima la schermata di scatto"; exit 1; }
SCHERMATA="$(firma)"
"$D/ruota.sh" 1 >/dev/null; sleep 2; passo "rotazione 1" "in uso"
"$D/ruota.sh" 0 >/dev/null; sleep 2; passo "rotazione 0" "in uso"
adb shell input keyevent KEYCODE_HOME; passo "HOME" "libera"
avvia_app >/dev/null; passo "ritorno dal launcher" "in uso"
"$D/riavvia-processo.sh" >/dev/null 2>&1 || { echo "FAIL riavvia-processo.sh"; KO=1; }
passo "processo ucciso e riavviato" "in uso"
N="$(adb shell dumpsys activity activities | grep -c 'Hist .*paintlapse/.MainActivity' || true)"
if [ "$(firma)" = "$SCHERMATA" ]; then echo "OK   stessa schermata dopo il riavvio"; else echo "FAIL schermata diversa dopo il riavvio"; KO=1; fi
if [ "$N" -le 1 ]; then echo "OK   una sola MainActivity"; else echo "FAIL $N MainActivity nel task"; KO=1; fi
adb shell input keyevent KEYCODE_BACK; passo "BACK" "libera"
"$D/ruota.sh" 0 >/dev/null
[ "$KO" = 0 ] && echo "ciclo camera OK" || echo "ciclo camera FALLITO"
exit "$KO"
