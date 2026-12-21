#!/usr/bin/env bash
# Uso: scripts/rilascia.sh [--url URL] [--consenti-branch] <versionCode> <versionName> "<note>"
# Prepara in locale una versione da pubblicare: APK release firmato, manifest, mapping.txt, archivio privato
# e tag git annotato v<versionName>. NON fa push e non pubblica nulla: stampa i comandi per farlo.
#   --url URL           manifest di aggiornamento (https); default: updateManifestUrl di gradle.properties.
#                       L'apkUrl del manifest sta nella stessa cartella di questo URL.
#   --consenti-branch   salta il controllo «branch master o develop» (solo per provare lo script)
# Ambiente: PAINTLAPSE_ARCHIVIO = archivio privato fuori dal repo (default ~/paintlapse-rilasci).
# Esce al primo problema, senza creare cartelle né tag: i controlli vengono prima, la produzione dopo.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
cd "$ROOT"

# Impronta SHA-256 del certificato di rilascio (docs/unita/01-build/README.md). Se cambia, la chiave è sbagliata.
IMPRONTA_ATTESA="5a1e12798201f09b6df88f9c55ee98178ee0e3ff2c34b6ca052240929fc7620c"

errore() { echo "errore: $*" >&2; exit 1; }

URL=""; CONSENTI_BRANCH=0
while [[ "${1:-}" == --* ]]; do
  case "$1" in
    --url) URL="${2:?manca URL}"; shift 2 ;;
    --consenti-branch) CONSENTI_BRANCH=1; shift ;;
    *) echo "opzione sconosciuta: $1" >&2; exit 2 ;;
  esac
done
[ $# -eq 3 ] || { sed -n '2,3p' "$0" >&2; exit 2; }
CODE="$1"; NAME="$2"; NOTE="$3"

# --- 1. Argomenti -------------------------------------------------------------
[[ "$CODE" =~ ^[1-9][0-9]*$ ]] || errore "versionCode deve essere un intero > 0 (ricevuto '$CODE')"
[[ "$NAME" =~ ^[0-9A-Za-z][0-9A-Za-z._-]*$ ]] || errore "versionName '$NAME': ammessi lettere, cifre, punto, trattino e underscore (finisce in nome file, URL e tag)"
[ -n "$NOTE" ] || errore "le note di rilascio non possono essere vuote"

# --- 2. URL del manifest ------------------------------------------------------
if [ -z "$URL" ]; then
  URL="$(sed -n 's/^updateManifestUrl=//p' gradle.properties | tail -n1 | tr -d '\r' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
fi
[ -n "$URL" ] || errore "updateManifestUrl è vuoto (gradle.properties o --url): una release così non potrebbe aggiornarsi da sola"
[[ "$URL" == https://* ]] || errore "updateManifestUrl deve iniziare con https:// (valore: '$URL')"
[[ "$URL" =~ ^https://[^/[:space:]?#]+/([^[:space:]?#]*[^/[:space:]?#])$ ]] || errore "updateManifestUrl deve puntare a un file, senza spazi, query o frammento (valore: '$URL')"
BASE="${URL%/*}"
MANIFEST_NOME="${URL##*/}"
APK_NOME="paintlapse-$NAME.apk"
APK_URL="$BASE/$APK_NOME"

# --- 3. Versioni e archivio ---------------------------------------------------
ARCH="${PAINTLAPSE_ARCHIVIO:-$HOME/paintlapse-rilasci}"
ULTIMO=0
if [ -d "$ARCH" ]; then
  while IFS= read -r d; do
    n="$(basename "$d")"
    [[ "$n" =~ ^[0-9]+$ ]] && [ "$n" -gt "$ULTIMO" ] && ULTIMO="$n"
  done < <(find "$ARCH" -mindepth 1 -maxdepth 1 -type d)
fi
[ "$CODE" -gt "$ULTIMO" ] || errore "versionCode $CODE non cresce: l'ultimo archiviato in $ARCH è $ULTIMO"
[ ! -e "$ROOT/rilasci/$CODE" ] || errore "esiste già rilasci/$CODE: cancellala a mano se è una prova da buttare"
[ ! -e "$ARCH/$CODE" ] || errore "esiste già $ARCH/$CODE"

# --- 4. Git -------------------------------------------------------------------
[ -z "$(git status --porcelain)" ] || { git status --short | head -n 10 >&2; errore "working tree non pulita: committa o metti da parte le modifiche"; }
BRANCH="$(git branch --show-current)"
if [ "$CONSENTI_BRANCH" = 0 ]; then
  case "$BRANCH" in
    master) ;;
    develop) echo "ATTENZIONE: rilascio da develop; di norma si rilascia da master dopo la revisione di Mirko." >&2 ;;
    *) errore "branch '$BRANCH': si rilascia solo da master o develop (--consenti-branch solo per provare lo script)" ;;
  esac
fi
TAG="v$NAME"
git rev-parse -q --verify "refs/tags/$TAG" >/dev/null && errore "il tag $TAG esiste già"
[ -f keystore.properties ] || errore "keystore.properties assente: la release uscirebbe non firmata"

# --- 5. Build e controlli -----------------------------------------------------
echo "1/4 verifica (build debug, lint, test)…"
scripts/verifica.sh | tail -n 3
echo "2/4 build di release $NAME ($CODE)…"
scripts/verifica.sh assembleRelease "-PversionCode=$CODE" "-PversionName=$NAME" "-PupdateManifestUrl=$URL" | tail -n 3
scripts/controlla-dex.sh
scripts/controlla-schema.sh | tail -n 1
[ -z "$(git status --porcelain)" ] || { git status --short | head -n 10 >&2; errore "la build ha modificato file tracciati"; }

APK="$(find app/build/outputs/apk/release -name '*.apk')"
[ "$(printf '%s\n' "$APK" | grep -c .)" -eq 1 ] || errore "atteso un solo APK in app/build/outputs/apk/release, trovati: ${APK:-nessuno}"
BT="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n1)"
CERT="$("$BT/apksigner" verify --print-certs "$APK" 2>&1)" || { echo "$CERT" | head -n 5 >&2; errore "apksigner: l'APK non è firmato correttamente"; }
IMPRONTA="$(sed -n 's/.*certificate SHA-256 digest: *//p' <<<"$CERT" | head -n1 | tr -d ':[:space:]' | tr 'A-F' 'a-f')"
[ "$IMPRONTA" = "$IMPRONTA_ATTESA" ] || errore "impronta del certificato '$IMPRONTA' diversa da quella attesa: firmato con la chiave sbagliata"
# L'URL del manifest è dentro l'APK (BuildConfig): senza, il telefono non saprebbe dove cercare gli aggiornamenti.
D="$(mktemp -d)"; trap 'rm -rf "$D"' EXIT
unzip -q -o "$APK" 'classes*.dex' -d "$D"
grep -aqF -- "$URL" "$D"/classes*.dex || errore "l'URL del manifest non risulta nell'APK"

# --- 6. Produzione in una cartella temporanea, poi spostata -------------------
echo "3/4 manifest e archivio…"
OUT="$D/out"; mkdir "$OUT"
cp "$APK" "$OUT/$APK_NOME"
MAPPING="app/build/outputs/mapping/release/mapping.txt"
[ -s "$MAPPING" ] || errore "mapping.txt assente o vuoto ($MAPPING): senza, i crash della release non si leggono"
cp "$MAPPING" "$OUT/mapping.txt"
scripts/manifest-aggiornamento.sh "$OUT/$APK_NOME" "$APK_URL" "$NOTE" >"$OUT/manifest.json"
# Stesse regole di parseManifest() (update/UpdateManifest.kt) + coerenza con APK e argomenti.
python3 -I - "$OUT/manifest.json" "$OUT/$APK_NOME" "$CODE" "$NAME" "$APK_URL" "$NOTE" <<'PY'
import hashlib, json, re, sys
f, apk, code, name, url, note = sys.argv[1:7]
m = json.load(open(f, encoding="utf-8"))
campi = {"versionCode", "versionName", "apkUrl", "sha256", "notes"}
def no(msg): sys.exit("errore: manifest incoerente: " + msg)
if set(m) != campi: no(f"campi {sorted(m)} invece di {sorted(campi)}")
if type(m["versionCode"]) is not int or m["versionCode"] != int(code): no("versionCode")
if m["versionName"] != name: no("versionName")
if not re.fullmatch(r"[0-9a-fA-F]{64}", m["sha256"]): no("sha256 non è di 64 cifre esadecimali")
if m["sha256"] != hashlib.sha256(open(apk, "rb").read()).hexdigest(): no("sha256 diverso dal file")
if m["apkUrl"] != url or not m["apkUrl"].startswith("https://"): no("apkUrl")
if m["notes"] != note: no("notes")
PY

mkdir -p "$ROOT/rilasci" "$ARCH"
mv "$OUT" "$ROOT/rilasci/$CODE"
mkdir -m 700 "$ARCH/$CODE"
cp "$ROOT/rilasci/$CODE/"* "$ARCH/$CODE/"
echo "4/4 tag git…"
git tag -a "$TAG" -m "PaintLapse $NAME (versionCode $CODE)"

# --- 7. Riepilogo e comandi da eseguire a mano --------------------------------
R="rilasci/$CODE"
SHA="$(python3 -I -c 'import json,sys; print(json.load(open(sys.argv[1]))["sha256"])' "$R/manifest.json")"
cat <<EOF

Pronto: PaintLapse $NAME (versionCode $CODE), firmato con la chiave di rilascio (impronta verificata).
  APK       $R/$APK_NOME   sha256 $SHA
  Manifest  $R/manifest.json   (da pubblicare come $MANIFEST_NOME)
  Mapping   $R/mapping.txt   PRIVATO: non va nel repository dei rilasci
  Archivio  $ARCH/$CODE   (copia privata: includila nei backup insieme alla chiave)
  Tag       $TAG   (solo locale)

Non è stato pubblicato nulla. Per pubblicare, nel clone del repository dei rilasci:
  cp $ROOT/$R/$APK_NOME  <clone>/
  cp $ROOT/$R/manifest.json  <clone>/$MANIFEST_NOME
  cd <clone> && git add $APK_NOME $MANIFEST_NOME && git commit -m "PaintLapse $NAME" && git push
  (l'URL pubblico deve essere $URL; controllalo con: curl -fsSI $URL)
Opzionale, nel repository dell'app: git push origin $TAG

Prima installazione sul telefono di lei (Auto Blocker disattivato per il tempo dell'installazione):
  adb install -r $ROOT/$R/$APK_NOME
Solo la release firmata, mai debug né staging; mai 'adb uninstall' (cancella i dati dell'app).
EOF
