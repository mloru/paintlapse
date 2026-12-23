#!/usr/bin/env bash
# Uso: scripts/chiudi-unita.sh <branch>
# Con working tree pulita e <branch> attivo: passa a develop e fa merge --no-ff.
set -euo pipefail
[ $# -eq 1 ] || { echo "uso: chiudi-unita.sh <branch>"; exit 2; }
cd "$(dirname "${BASH_SOURCE[0]}")/.."
B="$1"
[ -z "$(git status --porcelain)" ] || { echo "errore: working tree non pulita"; git status --short | head -n 10; exit 1; }
[ "$(git branch --show-current)" = "$B" ] || { echo "errore: branch corrente '$(git branch --show-current)' != '$B'"; exit 1; }
git switch -q develop
git merge --no-ff "$B" -m "Merge $B" >/dev/null
git log --oneline -1
