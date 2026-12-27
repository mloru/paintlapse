#!/usr/bin/env bash
# Uso: scripts/controlla-pubblicazione.sh <versionCode>
# Dopo aver pubblicato un rilascio preparato da rilascia.sh: scarica dall'URL pubblico il manifest e l'APK e
# controlla che siano identici a quelli di rilasci/<N>/ (o dell'archivio): manifest uguale byte per byte,
# sha256 dell'APK online = sha256 nel manifest. Un APK sbagliato verrebbe scartato dal telefono a ogni controllo.
# Solo lettura (richieste GET all'URL del manifest e dell'apkUrl). Exit 0 solo se tutto coincide.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
cd "$ROOT"
errore() { echo "errore: $*" >&2; exit 1; }
[ $# -eq 1 ] && [[ "$1" =~ ^[1-9][0-9]*$ ]] || { sed -n '2p' "$0" >&2; exit 2; }
N="$1"
ARCH="${PAINTLAPSE_ARCHIVIO:-$HOME/paintlapse-rilasci}"
R="$ROOT/rilasci/$N"; [ -f "$R/manifest.json" ] || R="$ARCH/$N"
[ -f "$R/manifest.json" ] && [ -f "$R/url.txt" ] || errore "manca manifest.json o url.txt in rilasci/$N e in $ARCH/$N"
URL="$(head -n1 "$R/url.txt" | tr -d '\r')"
D="$(mktemp -d)"; trap 'rm -rf "$D"' EXIT
scarica() {  # url file
  curl -fsSL --proto '=https' --proto-redir '=https' --max-time 120 -o "$2" "$1" || errore "download fallito: $1 (non pubblicato, o rete assente)"
}
scarica "$URL" "$D/manifest.json"
cmp -s "$D/manifest.json" "$R/manifest.json" || { diff "$D/manifest.json" "$R/manifest.json" | head -n 10 >&2; errore "il manifest online ($URL) è diverso da quello del rilascio $N"; }
read -r APK_URL SHA < <(python3 -I -c 'import json,sys; m=json.load(open(sys.argv[1],encoding="utf-8")); print(m["apkUrl"], m["sha256"])' "$D/manifest.json")
scarica "$APK_URL" "$D/apk"
SHA_ONLINE="$(sha256sum "$D/apk" | cut -d' ' -f1)"
[ "$SHA_ONLINE" = "$SHA" ] || errore "l'APK online ($APK_URL) ha sha256 $SHA_ONLINE, il manifest dice $SHA"
echo "pubblicazione OK: rilascio $N, manifest identico, APK online con sha256 $SHA"
cat <<EOT

DA FARE (Mirko): copia il rilascio $N sulla chiavetta della chiave di firma, mettendo il suo nome al posto di NOME:
  cp -r "$ARCH/$N" /media/$USER/NOME/paintlapse/paintlapse-rilasci/ && sync
EOT
