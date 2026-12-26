#!/usr/bin/env bash
# Uso: scripts/manifest-aggiornamento.sh [--sha HEX] [--version-code N] <apk> <apkUrl> [note]
# Stampa su stdout il manifest JSON (versionCode, versionName, apkUrl, sha256, notes, changelog).
# changelog: le ultime versioni di CHANGELOG.md fino a quella dell'APK, che l'app mostra prima di installare.
# versionCode/versionName vengono dall'APK (aapt2 dump badging); sha256 dal file.
# --sha e --version-code sostituiscono i valori reali (servono per le prove negative).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
SHA=""; CODE=""
while [[ "${1:-}" == --* ]]; do
  case "$1" in
    --sha) SHA="${2:?manca HEX}"; shift 2 ;;
    --version-code) CODE="${2:?manca N}"; shift 2 ;;
    *) echo "opzione sconosciuta: $1"; exit 2 ;;
  esac
done
[ $# -ge 2 ] || { echo "uso: manifest-aggiornamento.sh [--sha HEX] [--version-code N] <apk> <apkUrl> [note]"; exit 2; }
APK="$1"; URL="$2"; NOTE="${3:-}"
[ -f "$APK" ] || { echo "errore: APK non trovato: $APK" >&2; exit 1; }
AAPT2="$(ls -d "$ANDROID_HOME"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n1)"
[ -n "$AAPT2" ] || { echo "errore: aapt2 non trovato in $ANDROID_HOME/build-tools" >&2; exit 1; }
# Prima l'output intero in una variabile: con grep -m1 in pipe, aapt2 prende SIGPIPE e pipefail uccide lo script.
BADGING="$("$AAPT2" dump badging "$APK")"
BADGING="$(grep -m1 '^package:' <<<"$BADGING")"
VC="$(sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" <<<"$BADGING")"
VN="$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" <<<"$BADGING")"
[ -n "$VC" ] || { echo "errore: versionCode non letto dall'APK" >&2; exit 1; }
[ -n "$SHA" ] || SHA="$(sha256sum "$APK" | cut -d' ' -f1)"
[ -n "$CODE" ] || CODE="$VC"
python3 -I - "$CODE" "$VN" "$URL" "$SHA" "$NOTE" "$ROOT/CHANGELOG.md" <<'PY'
import json, re, sys
c, n, u, s, note, changelog = sys.argv[1:7]
# «changelog»: le ultime versioni pubblicate, perché l'app possa mostrare le novità prima di installare. Al massimo 10, e il manifest intero
# sotto i 48 KB (l'app rifiuta oltre i 64: MAX_MANIFEST_BYTES in Downloader.kt): se non ci stanno, si tolgono le più vecchie.
MAX_VERSIONI, MAX_BYTE = 10, 48 * 1024
blocchi = re.split(r"(?m)^(?=## )", open(changelog, encoding="utf-8").read())
def codice(b):
    m = re.match(r"## \S+ \(versionCode (\d+)\) — ", b)
    return int(m.group(1)) if m else None
versioni = [b.strip() for b in blocchi if codice(b) is not None and codice(b) <= int(c)][:MAX_VERSIONI]
while True:
    m = {"versionCode": int(c), "versionName": n, "apkUrl": u, "sha256": s, "notes": note}
    if versioni: m["changelog"] = "\n\n".join(versioni)
    testo = json.dumps(m, ensure_ascii=False, indent=2)
    if len(testo.encode()) <= MAX_BYTE: break
    if not versioni: sys.exit("errore: manifest oltre 48 KB anche senza changelog: accorcia le note")
    versioni.pop()
print(testo)
PY
