#!/usr/bin/env bash
# Uso: scripts/controlla-schema.sh
# Schemi Room (app/schemas/**/N.json): errore se un json già committato è modificato o cancellato,
# errore se nella storia di HEAD un commit ha modificato/cancellato un json esistente o la cartella è sparita,
# avviso se ce n'è uno nuovo non tracciato, errore se la versione di @Database non ha il suo json.
set -uo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
D=app/schemas
RC=0
STORIA="$(git log --no-renames --diff-filter=MD --format='%h %s' --name-only -- "$D" 2>/dev/null)"
if [ -n "$STORIA" ]; then
  echo "ERRORE: nella storia un commit modifica/cancella uno schema già committato (mai riscrivere un N.json):"
  echo "$STORIA"; RC=1
fi
# Copie di sicurezza di riferimento (docs/unita/16-copia-dati): stessa regola, sul telefono di lei può esserci una copia scritta così.
COPIE=app/src/androidTest/assets/copie
TOCCATE="$(git log --no-renames --diff-filter=MD --format='%h %s' --name-only -- "$COPIE"; git diff HEAD --name-only --diff-filter=MDRT -- "$COPIE")"
if [ -n "$TOCCATE" ]; then
  echo "ERRORE: copia di riferimento modificata/cancellata in $COPIE (si aggiunge un file nuovo, i vecchi restano):"
  echo "$TOCCATE"; RC=1
fi
if [ ! -d "$D" ]; then
  if [ -n "$(git log -1 --format=%h -- "$D" 2>/dev/null)" ]; then
    echo "ERRORE: la cartella $D era stata committata ma ora non c'è"; exit 1
  fi
  [ $RC -eq 0 ] || exit 1
  echo "schema: nessuna cartella $D (Room non ancora configurata): niente da controllare"; exit 0
fi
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
