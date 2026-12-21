#!/usr/bin/env bash
# Uso: scripts/sessioni.sh [paintingId]
# Solo lettura, solo build debug (run-as) e solo su emulatore o dispositivi di sviluppo.
# Copia databases/paintlapse.db (+ -wal e -shm) in verifiche/db/ e stampa le sessioni:
# id, quadro, data (UTC), ae_locked, awb_locked, path scatto originale. Con paintingId, solo quel quadro.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
solo_dispositivi_sviluppo "leggere il database dell'app (run-as)"
adb shell run-as "$PKG" true >/dev/null 2>&1 || { echo "errore: run-as non disponibile (build non debuggable o app non installata)"; exit 1; }
ID="${1:-}"
[[ -z "$ID" || "$ID" =~ ^[0-9]+$ ]] || { echo "uso: sessioni.sh [paintingId numerico]"; exit 2; }
DIR="$ROOT/verifiche/db"
mkdir -p "$DIR"
rm -f "$DIR"/paintlapse.db "$DIR"/paintlapse.db-wal "$DIR"/paintlapse.db-shm
adb exec-out run-as "$PKG" cat databases/paintlapse.db >"$DIR/paintlapse.db"
[ -s "$DIR/paintlapse.db" ] || { echo "errore: database vuoto o assente (l'app è mai stata avviata?)"; exit 1; }
for s in -wal -shm; do
  adb exec-out run-as "$PKG" cat "databases/paintlapse.db$s" >"$DIR/paintlapse.db$s" 2>/dev/null || true
  [ -s "$DIR/paintlapse.db$s" ] || rm -f "$DIR/paintlapse.db$s"
done
python3 -I - "$DIR/paintlapse.db" "$ID" <<'PY'
import sqlite3, sys, datetime
db = sqlite3.connect("file:" + sys.argv[1] + "?mode=ro", uri=True)
q = ("select s.id, s.painting_id, p.title, s.taken_at, s.ae_locked, s.awb_locked, s.original_path "
     "from session s left join painting p on p.id = s.painting_id")
args = ()
if sys.argv[2]:
    q += " where s.painting_id = ?"; args = (int(sys.argv[2]),)
rows = db.execute(q + " order by s.painting_id, s.taken_at, s.id", args).fetchall()
if not rows:
    print("(nessuna sessione)"); sys.exit(0)
print("id quadro data(UTC) ae awb path")
for i, pid, title, t, ae, awb, path in rows:
    d = datetime.datetime.fromtimestamp(t / 1000, datetime.timezone.utc).strftime("%Y-%m-%d %H:%M:%S") if t else "-"
    print(f"{i} {pid}:{title} {d} ae={ae} awb={awb} {path}")
PY
