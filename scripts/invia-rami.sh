#!/usr/bin/env bash
# Uso: scripts/invia-rami.sh [--prova]
# Invia a origin tutti i rami locali, compresi quelli creati in futuro (l'elenco si legge ogni volta da git).
# Mai push forzati e mai cancellazioni: un ramo che su GitHub ha commit in più viene rifiutato e segnalato, gli altri passano.
# ATTENZIONE: il repository è pubblico, quindi tutto ciò che è committato nei rami diventa visibile. I tag non si inviano.
#   --prova   mostra cosa farebbe, senza inviare nulla
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
OPZIONI=()
case "${1:-}" in
  "") ;;
  --prova) OPZIONI=(--dry-run) ;;
  *) sed -n '2,6p' "$0"; exit 2 ;;
esac
echo "rami locali: $(git for-each-ref --format='%(refname:short)' refs/heads | paste -sd' ')"
if [ -n "$(git status --porcelain)" ]; then echo "nota: ci sono modifiche non committate, non verranno inviate"; fi
if git push "${OPZIONI[@]}" origin --all; then
  [ -n "${1:-}" ] && echo "prova finita: non ho inviato nulla" || echo "tutti i rami sono su GitHub"
else
  echo "errore: qualche ramo non è stato inviato (vedi «rejected» sopra). Aggiornalo con git pull, poi riprova."; exit 1
fi
