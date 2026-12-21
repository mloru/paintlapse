#!/usr/bin/env bash
# Uso: scripts/foto.sh [NN]
# Solo lettura, solo build debug (usa run-as) e solo su emulatore o dispositivi di sviluppo.
# Elenca files/paintings/** (byte) e cache/scatti/, segnala i .tmp rimasti (exit 1), copia la foto più
# recente (nome = timestamp UTC, quindi l'ordine alfabetico è quello cronologico) in verifiche/NN/ultima.jpg
# (NN default 08) e stampa larghezza×altezza, formato ed EXIF orientation (assente = nessun EXIF).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
NN="${1:-08}"
solo_dispositivi_sviluppo "leggere i file privati dell'app (run-as)"
adb shell run-as "$PKG" true >/dev/null 2>&1 || { echo "errore: run-as non disponibile (build non debuggable o app non installata)"; exit 1; }
# adb shell concatena gli argomenti senza virgolette: il comando va passato come una stringa sola.
ras() { adb shell "run-as $PKG $*" | tr -d '\r'; }

echo "== files/paintings"
FILES="$(ras find files/paintings -type f -exec stat -c '%s\ %n' {} + 2>/dev/null | sort -k2 || true)"
[ -n "$FILES" ] && echo "$FILES" || echo "(vuota)"
echo "== cache/scatti"
CACHE="$(ras find cache/scatti -type f -exec stat -c '%s\ %n' {} + 2>/dev/null | sort -k2 || true)"
[ -n "$CACHE" ] && echo "$CACHE" || echo "(vuota)"

KO=0
TMP="$(printf '%s\n%s\n' "$FILES" "$CACHE" | grep '\.tmp$' || true)"
if [ -n "$TMP" ]; then echo "ATTENZIONE file temporanei rimasti:"; echo "$TMP"; KO=1; fi
[ -z "$CACHE" ] || echo "ATTENZIONE: cache/scatti non vuota (normale solo durante uno scatto)"

ULTIMA="$(printf '%s\n' "$FILES" | awk '{print $2}' | grep '\.jpg$' | awk -F/ '{print $NF " " $0}' | sort | tail -n1 | cut -d' ' -f2 || true)"
if [ -z "$ULTIMA" ]; then echo "nessuna foto"; exit "$KO"; fi
mkdir -p "$ROOT/verifiche/$NN"
OUT="$ROOT/verifiche/$NN/ultima.jpg"
adb exec-out run-as "$PKG" cat "$ULTIMA" >"$OUT"
echo "== ultima: $ULTIMA -> $OUT"
python3 -I - "$OUT" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1])
exif = im.getexif()
print(f"{im.width}x{im.height} {im.format} exif_orientation={exif.get(274, 'assente')} exif_tag={len(exif)}")
PY
exit "$KO"
