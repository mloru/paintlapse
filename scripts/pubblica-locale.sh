#!/usr/bin/env bash
# Uso: scripts/pubblica-locale.sh N [--solo-build] [--sha-errato] [--firma-diversa] [--code-manifest M]
#      scripts/pubblica-locale.sh stop
# Compila staging con versionCode N, copia l'APK in verifiche/aggiornamento/, scrive update.json e
# serve la cartella su 127.0.0.1:8000 (http.server in background, pid in .server.pid) + adb reverse.
#   --solo-build       compila e copia soltanto (niente manifest, server, reverse)
#   --sha-errato       il manifest dichiara un SHA-256 sbagliato (prova HASH_MISMATCH)
#   --firma-diversa    ri-firma la copia con una chiave usa e getta (prova APK_INVALID per la firma)
#   --code-manifest M  il manifest dichiara versionCode M invece di quello reale dell'APK
#   stop               ferma il server e rimuove il reverse (da fare sempre a fine lavoro)
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
PORTA=8000
DIR="$ROOT/verifiche/aggiornamento"
PIDF="$DIR/.server.pid"
ferma() {
  if [ -f "$PIDF" ]; then kill "$(cat "$PIDF")" 2>/dev/null || true; rm -f "$PIDF"; fi
  adb reverse --remove "tcp:$PORTA" >/dev/null 2>&1 || true
}
[ $# -ge 1 ] || { sed -n '2,3p' "$0"; exit 2; }
if [ "$1" = stop ]; then ferma; echo "server e reverse fermati"; exit 0; fi
N="$1"; shift
[[ "$N" =~ ^[0-9]+$ ]] || { echo "errore: N deve essere un numero"; exit 2; }
SOLO=0; SHAERR=0; FIRMA=0; CM=""
while [ $# -gt 0 ]; do
  case "$1" in
    --solo-build) SOLO=1 ;; --sha-errato) SHAERR=1 ;; --firma-diversa) FIRMA=1 ;;
    --code-manifest) CM="${2:?manca M}"; shift ;;
    *) echo "opzione sconosciuta: $1"; exit 2 ;;
  esac
  shift
done
[ "$SOLO" = 1 ] || solo_dispositivi_sviluppo "pubblicare in locale (adb reverse; lo staging punta a 127.0.0.1)"
"$ROOT/scripts/verifica.sh" assembleStaging "-PversionCode=$N" "-PversionName=1.0-staging$N" | tail -n 5
SRC="$(find "$ROOT/app/build/outputs/apk/staging" -name '*.apk' | head -n1)"
[ -n "$SRC" ] || { echo "errore: APK staging non trovato"; exit 1; }
mkdir -p "$DIR"
APK="$DIR/paintlapse-$N.apk"
cp "$SRC" "$APK"
if [ "$FIRMA" = 1 ]; then
  KS="$DIR/usa-e-getta.jks"
  [ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass provaprova -keypass provaprova -alias x \
    -keyalg RSA -keysize 2048 -validity 30 -dname "CN=usa e getta" >/dev/null 2>&1
  APKSIGNER="$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -n1)"
  "$APKSIGNER" sign --ks "$KS" --ks-pass pass:provaprova --key-pass pass:provaprova "$APK" 2>/dev/null
  rm -f "$APK.idsig"
fi
if [ "$SOLO" = 1 ]; then echo "APK pronto: $APK"; exit 0; fi
ARGS=()
[ "$SHAERR" = 0 ] || ARGS+=(--sha "$(printf '0%.0s' {1..64})")
[ -z "$CM" ] || ARGS+=(--version-code "$CM")
"$ROOT/scripts/manifest-aggiornamento.sh" "${ARGS[@]}" "$APK" "paintlapse-$N.apk" "build locale $N" >"$DIR/update.json"
ferma
nohup python3 -m http.server "$PORTA" --bind 127.0.0.1 --directory "$DIR" >"$DIR/server.log" 2>&1 &
echo $! >"$PIDF"
sleep 1
adb reverse "tcp:$PORTA" "tcp:$PORTA" >/dev/null
curl -fsS "http://127.0.0.1:$PORTA/update.json" >/dev/null || { echo "errore: il server non risponde"; exit 1; }
echo "pubblicata build $N su http://127.0.0.1:$PORTA/update.json (pid $(cat "$PIDF"))"
