#!/usr/bin/env bash
# Uso: scripts/controlla-schema.sh
# Schemi Room (app/schemas/**/N.json): errore se un json già committato è modificato o cancellato,
# avviso se ce n'è uno nuovo non tracciato, errore se la versione di @Database non ha il suo json.
set -uo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
D=app/schemas
RC=0
[ -d "$D" ] || { echo "schema: nessuna cartella $D (Room non ancora configurata): niente da controllare"; exit 0; }
MOD="$(git diff HEAD --name-only --diff-filter=MDRT -- "$D" 2>/dev/null)"
if [ -n "$MOD" ]; then
  echo "ERRORE: schema già committato modificato/cancellato (non si tocca mai, serve una nuova versione):"
  echo "$MOD"; RC=1
fi
NEW="$(git ls-files --others --exclude-standard -- "$D")"
if [ -n "$NEW" ]; then echo "AVVISO: schema nuovo non tracciato, committalo:"; echo "$NEW"; fi
V="$(grep -rh -A6 '@Database' --include='*.kt' app/src/main 2>/dev/null | grep -oE 'version *= *[0-9]+' | head -n1 | grep -oE '[0-9]+')"
if [ -n "$V" ]; then
  if ! ls "$D"/*/"$V".json >/dev/null 2>&1; then
    echo "ERRORE: @Database version = $V ma manca $D/<db>/$V.json (compila per generarlo e committalo)"; RC=1
  fi
fi
[ $RC -eq 0 ] && echo "schema OK${V:+ (versione $V)}"
exit $RC
