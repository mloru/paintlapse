#!/usr/bin/env bash
# Uso: scripts/rilascia.sh [--url URL] [--da-develop] [--consenti-branch] [--primo-rilascio] [--cambia-url] <versionCode> <versionName> "<note>"
# Prepara in locale una versione da pubblicare: APK release firmato, manifest, mapping.txt, archivio privato
# e tag git annotato v<versionName>. NON fa push e non pubblica nulla: stampa i comandi per farlo.
#   --url URL           manifest di aggiornamento (https); default: updateManifestUrl di gradle.properties.
#                       L'apkUrl del manifest sta nella stessa cartella di questo URL (con GitHub Releases: nella
#                       release v<versionName>). Un URL diverso da
#                       gradle.properties è ammesso solo con --consenti-branch (prove).
#   --da-develop        eccezione: rilascia da develop invece che da master. Dopo la pubblicazione il tag va unito a master.
#   --consenti-branch   salta i controlli «branch master» e voce in CHANGELOG.md (solo per provare lo script)
#   --primo-rilascio    il manifest pubblicato può non esistere (404) o non essere raggiungibile; ammesso solo se
#                       non esiste nessun tag v* e nessuna cartella nell'archivio. Senza questo flag il manifest
#                       pubblicato DEVE essere letto: un errore di rete ferma lo script, mai un salto silenzioso.
#   --cambia-url        accetta un URL diverso da quello dell'ultimo rilascio. Quasi sempre è un errore: i telefoni
#                       già installati leggono l'URL che hanno dentro l'APK e non vedranno mai il nuovo manifest.
# CHANGELOG.md deve avere la voce della versione con la data: «## <versionName> (versionCode <N>) — gg/mm/aaaa, hh:mm».
# Il versionCode deve superare il massimo tra: archivio privato, tag v* (versionCode nel messaggio) e manifest pubblicato.
# L'URL del manifest è registrato in rilasci/<N>/url.txt, nell'archivio e nel messaggio del tag.
# Ambiente: PAINTLAPSE_ARCHIVIO = archivio privato fuori dal repo, percorso assoluto (default ~/paintlapse-rilasci).
# Esce al primo problema, senza creare cartelle né tag: i controlli vengono prima, la produzione dopo.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
cd "$ROOT"

# Impronta SHA-256 del certificato di rilascio (docs/unita/01-build/README.md). Se cambia, la chiave è sbagliata.
IMPRONTA_ATTESA="5a1e12798201f09b6df88f9c55ee98178ee0e3ff2c34b6ca052240929fc7620c"
VERSION_CODE_MAX=2100000000   # limite di Android per versionCode

errore() { echo "errore: $*" >&2; exit 1; }

D="$(mktemp -d)"; trap 'rm -rf "$D"' EXIT

URL=""; CONSENTI_BRANCH=0; DA_DEVELOP=0; PRIMO=0; CAMBIA_URL=0
while [[ "${1:-}" == --* ]]; do
  case "$1" in
    --url) URL="${2:?manca URL}"; shift 2 ;;
    --da-develop) DA_DEVELOP=1; shift ;;
    --consenti-branch) CONSENTI_BRANCH=1; shift ;;
    --primo-rilascio) PRIMO=1; shift ;;
    --cambia-url) CAMBIA_URL=1; shift ;;
    *) echo "opzione sconosciuta: $1" >&2; exit 2 ;;
  esac
done
[ $# -eq 3 ] || { sed -n '2,3p' "$0" >&2; exit 2; }
CODE="$1"; NAME="$2"; NOTE="$3"

# --- 1. Argomenti -------------------------------------------------------------
[[ "$CODE" =~ ^[1-9][0-9]*$ ]] || errore "versionCode deve essere un intero > 0 (ricevuto '$CODE')"
[ "${#CODE}" -le 10 ] && [ "$CODE" -le "$VERSION_CODE_MAX" ] || errore "versionCode $CODE troppo grande: Android accetta al massimo $VERSION_CODE_MAX"
[[ "$NAME" =~ ^[0-9A-Za-z][0-9A-Za-z._-]*$ ]] || errore "versionName '$NAME': ammessi lettere, cifre, punto, trattino e underscore (finisce in nome file, URL e tag)"
[ -n "$NOTE" ] || errore "le note di rilascio non possono essere vuote"
# Branch: si rilascia da master; develop è un'eccezione da dichiarare (deciso da Mirko il 27/12/2026).
BRANCH="$(git branch --show-current)"
if [ "$CONSENTI_BRANCH" = 0 ]; then
  case "$BRANCH" in
    master) ;;
    develop)
      [ "$DA_DEVELOP" = 1 ] || errore "si rilascia da master: unisci prima develop in master (git switch master && git merge --no-ff develop -m 'Merge develop: versione $NAME') e rilancia da lì. Solo in casi eccezionali: --da-develop"
      echo "ATTENZIONE (--da-develop): rilascio eccezionale da develop; dopo la pubblicazione va unito a master." >&2 ;;
    *) errore "branch '$BRANCH': si rilascia solo da master (--consenti-branch solo per provare lo script)" ;;
  esac
fi
if [ "$CONSENTI_BRANCH" = 0 ]; then
  VOCE="## $NAME (versionCode $CODE) — "
  DATA="$(awk -v v="$VOCE" 'index($0, v) == 1 { print substr($0, length(v) + 1); exit }' CHANGELOG.md)"
  [[ "$DATA" =~ ^[0-9]{2}/[0-9]{2}/[0-9]{4},\ [0-9]{2}:[0-9]{2}$ ]] || errore "in CHANGELOG.md serve la riga «${VOCE}gg/mm/aaaa, hh:mm» (data trovata: '${DATA:-nessuna}'): completa la voce e committa"
fi

# --- 2. URL del manifest ------------------------------------------------------
URL_GRADLE="$(sed -n 's/^updateManifestUrl=//p' gradle.properties | tail -n1 | tr -d '\r' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
[ -n "$URL" ] || URL="$URL_GRADLE"
[ -n "$URL" ] || errore "updateManifestUrl è vuoto (gradle.properties o --url): una release così non potrebbe aggiornarsi da sola"
if [ "$URL" != "$URL_GRADLE" ] && [ "$CONSENTI_BRANCH" = 0 ]; then
  errore "--url diverso da updateManifestUrl di gradle.properties ('${URL_GRADLE}'): per una release vera correggi gradle.properties e committa (--url vale solo con --consenti-branch, per le prove)"
fi
[[ "$URL" == https://* ]] || errore "updateManifestUrl deve iniziare con https:// (valore: '$URL')"
[[ "$URL" =~ ^https://[^/[:space:]?#]+/([^[:space:]?#]*[^/[:space:]?#])$ ]] || errore "updateManifestUrl deve puntare a un file, senza spazi, query o frammento (valore: '$URL')"
BASE="${URL%/*}"
MANIFEST_NOME="${URL##*/}"
APK_NOME="paintlapse-$NAME.apk"
APK_URL="$BASE/$APK_NOME"
# GitHub Releases: il manifest si legge da «latest», l'APK dalla release della sua versione (tag v<versionName>):
# così un manifest appena letto resta valido anche se nel frattempo esce una release più nuova.
RELEASES=""
if [[ "$URL" =~ ^(https://github\.com/[^/]+/[^/]+/releases)/latest/download/[^/]+$ ]]; then
  RELEASES="${BASH_REMATCH[1]}"
  APK_URL="$RELEASES/download/v$NAME/$APK_NOME"
fi

# --- 3. Versioni, archivio, tag, manifest pubblicato ---------------------------
ARCH="${PAINTLAPSE_ARCHIVIO:-$HOME/paintlapse-rilasci}"
[[ "$ARCH" == /* ]] || errore "PAINTLAPSE_ARCHIVIO deve essere un percorso assoluto (ricevuto '$ARCH'): uno relativo finirebbe dentro il repository"
[ ! -e "$ARCH" ] || [ -d "$ARCH" ] || errore "$ARCH esiste e non è una cartella"

# (a) archivio privato: versionCode massimo e URL registrato per quel rilascio
ARCH_MAX=0; ARCH_URL=""
if [ -d "$ARCH" ]; then
  while IFS= read -r d; do
    n="$(basename "$d")"
    if [[ "$n" =~ ^[0-9]+$ ]] && [ "$n" -gt "$ARCH_MAX" ]; then
      ARCH_MAX="$n"; ARCH_URL=""
      if [ -f "$d/url.txt" ]; then ARCH_URL="$(head -n1 "$d/url.txt" | tr -d '\r')"; fi
    fi
  done < <(find "$ARCH" -mindepth 1 -maxdepth 1 -type d)
fi

# (b) tag locali v*: il messaggio contiene «versionCode N» e «URL del manifest: …»
TAG_MAX=0; TAG_URL=""
while IFS= read -r t; do
  [ -n "$t" ] || continue
  msg="$(git for-each-ref "refs/tags/$t" --format='%(contents)')"
  c="$(sed -n 's/^PaintLapse .*(versionCode \([0-9][0-9]*\)).*$/\1/p' <<<"$msg" | head -n1)"
  [ -n "$c" ] || errore "il tag $t non ha «versionCode N» nel messaggio (non l'ha creato rilascia.sh?): non posso fidarmi dei tag; controllalo o cancellalo a mano"
  if [ "$c" -gt "$TAG_MAX" ]; then
    TAG_MAX="$c"; TAG_URL="$(sed -n 's/^URL del manifest: //p' <<<"$msg" | head -n1)"
  fi
done < <(git tag -l 'v*')

# (c) manifest pubblicato, letto dall'URL. 404 e rete assente valgono solo con --primo-rilascio (e solo senza rilasci).
PUBBLICATO=0; PUBBLICATO_ERR=""
HTTP="$(curl -sSL --proto '=https' --proto-redir '=https' --max-time 20 -o "$D/pubblicato.json" -w '%{http_code}' "$URL" 2>"$D/curl.err")" || {
  PUBBLICATO_ERR="non raggiungibile: $(head -n1 "$D/curl.err")"; HTTP=""; }
if [ -z "$PUBBLICATO_ERR" ]; then
  if [ "$HTTP" = 200 ]; then
    PUBBLICATO="$(python3 -I -c 'import json,sys
m=json.load(open(sys.argv[1],encoding="utf-8")); v=m["versionCode"]
assert type(v) is int and v>0
print(v)' "$D/pubblicato.json" 2>/dev/null)" || errore "il manifest pubblicato a $URL non è un JSON valido con un versionCode intero: controllalo a mano"
  else
    PUBBLICATO_ERR="risposta HTTP $HTTP (il manifest non esiste ancora?)"
  fi
fi

HA_PRECEDENTI=0
{ [ "$ARCH_MAX" -gt 0 ] || [ "$TAG_MAX" -gt 0 ]; } && HA_PRECEDENTI=1
if [ "$PRIMO" = 1 ]; then
  [ "$HA_PRECEDENTI" = 0 ] || errore "--primo-rilascio, ma esistono già rilasci (archivio: $ARCH_MAX, tag: $TAG_MAX): non è il primo; toglilo"
  [ "$PUBBLICATO" = 0 ] || errore "--primo-rilascio, ma il manifest pubblicato a $URL esiste già (versionCode $PUBBLICATO): non è il primo; toglilo"
  [ -z "$PUBBLICATO_ERR" ] || echo "ATTENZIONE (--primo-rilascio): manifest pubblicato $PUBBLICATO_ERR; procedo perché dichiari che è il primo rilascio." >&2
else
  [ -z "$PUBBLICATO_ERR" ] || errore "manifest pubblicato a $URL $PUBBLICATO_ERR. Non posso controllare che il versionCode cresca. Se è il primo rilascio e il manifest non esiste ancora, aggiungi --primo-rilascio; altrimenti ripeti quando la rete risponde"
fi

ULTIMO="$ARCH_MAX"; FONTE="archivio $ARCH"
[ "$TAG_MAX" -le "$ULTIMO" ] || { ULTIMO="$TAG_MAX"; FONTE="tag git v*"; }
[ "$PUBBLICATO" -le "$ULTIMO" ] || { ULTIMO="$PUBBLICATO"; FONTE="manifest pubblicato $URL"; }
[ "$CODE" -gt "$ULTIMO" ] || errore "versionCode $CODE non cresce: l'ultimo noto è $ULTIMO ($FONTE; archivio $ARCH_MAX, tag $TAG_MAX, pubblicato $PUBBLICATO)"
[ ! -e "$ROOT/rilasci/$CODE" ] || errore "esiste già rilasci/$CODE: cancellala a mano se è una prova da buttare"
[ ! -e "$ARCH/$CODE" ] || errore "esiste già $ARCH/$CODE"

# URL dell'ultimo rilascio (archivio e tag): è dentro l'APK dei telefoni già installati, non può cambiare.
controlla_url_precedente() {   # origine codice url
  [ "$2" -gt 0 ] || return 0
  if [ -z "$3" ]; then
    [ "$CAMBIA_URL" = 1 ] || errore "$1: il rilascio $2 non ha un URL registrato, non posso verificare che sia $URL (se sei sicuro: --cambia-url)"
  elif [ "$3" != "$URL" ]; then
    [ "$CAMBIA_URL" = 1 ] || errore "l'URL del manifest cambierebbe: $1 (rilascio $2) usa '$3', ora '$URL'. I telefoni già installati leggono il vecchio URL e non vedrebbero mai questo rilascio. Correggi gradle.properties, oppure --cambia-url se è voluto"
    echo "ATTENZIONE (--cambia-url): l'URL passa da '$3' a '$URL'. I telefoni già installati continueranno a leggere il vecchio URL: tieni aggiornato il vecchio manifest, o quei telefoni non si aggiorneranno più." >&2
  fi
}
controlla_url_precedente "archivio" "$ARCH_MAX" "$ARCH_URL"
controlla_url_precedente "tag git" "$TAG_MAX" "$TAG_URL"

# --- 4. Git -------------------------------------------------------------------
[ -z "$(git status --porcelain)" ] || { git status --short | head -n 10 >&2; errore "working tree non pulita: committa o metti da parte le modifiche"; }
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
campi = {"versionCode", "versionName", "apkUrl", "sha256", "notes", "changelog"}
def no(msg): sys.exit("errore: manifest incoerente: " + msg)
if set(m) != campi: no(f"campi {sorted(m)} invece di {sorted(campi)}")
if type(m["versionCode"]) is not int or m["versionCode"] != int(code): no("versionCode")
if m["versionName"] != name: no("versionName")
if not re.fullmatch(r"[0-9a-fA-F]{64}", m["sha256"]): no("sha256 non è di 64 cifre esadecimali")
if m["sha256"] != hashlib.sha256(open(apk, "rb").read()).hexdigest(): no("sha256 diverso dal file")
if m["apkUrl"] != url or not m["apkUrl"].startswith("https://"): no("apkUrl")
if m["notes"] != note: no("notes")
# L'app mostra queste novità prima di installare: la prima voce deve essere la versione che si pubblica.
if not m["changelog"].startswith(f"## {name} (versionCode {code}) — "): no("changelog: la prima voce non è questa versione")
PY

mkdir -p "$ROOT/rilasci"
[ -d "$ARCH" ] || mkdir -p -m 700 "$ARCH"
printf '%s\n' "$URL" >"$OUT/url.txt"
mv "$OUT" "$ROOT/rilasci/$CODE"
mkdir -m 700 "$ARCH/$CODE"
cp "$ROOT/rilasci/$CODE/"* "$ARCH/$CODE/"
# Solo i file pubblici, con i nomi definitivi: è la cartella da caricare (mapping.txt resta fuori).
mkdir "$ROOT/rilasci/$CODE/pubblica"
cp "$ROOT/rilasci/$CODE/$APK_NOME" "$ROOT/rilasci/$CODE/pubblica/"
cp "$ROOT/rilasci/$CODE/manifest.json" "$ROOT/rilasci/$CODE/pubblica/$MANIFEST_NOME"
echo "4/4 tag git…"
git tag -a "$TAG" -m "PaintLapse $NAME (versionCode $CODE)" -m "URL del manifest: $URL"

# --- 7. Riepilogo e comandi da eseguire a mano --------------------------------
R="rilasci/$CODE"
SHA="$(python3 -I -c 'import json,sys; print(json.load(open(sys.argv[1]))["sha256"])' "$R/manifest.json")"
if [ -n "$RELEASES" ]; then
  COME_PUBBLICARE="Per pubblicare su GitHub Releases:
  git push origin $TAG
  apri $RELEASES/new?tag=$TAG , titolo «PaintLapse $NAME», trascina i due file di $ROOT/$R/pubblica/
  NON spuntare «Set as a pre-release» (gli aggiornamenti leggono «latest») e pubblica."
else
  COME_PUBBLICARE="Per pubblicare: carica i due file di $ROOT/$R/pubblica/ nella cartella $BASE/
Consigliato, nel repository dell'app: git push origin $TAG"
fi
DOPO=""
case "$BRANCH" in
  master) DOPO="Poi invia master, così contiene la versione rilasciata:
  git push origin master
" ;;
  develop) DOPO="Rilascio da develop: porta la versione su master, che deve contenere tutte quelle rilasciate:
  git switch master && git merge --no-ff $TAG -m 'Merge develop: versione $NAME' && git push origin master
" ;;
esac
cat <<EOT

Pronto: PaintLapse $NAME (versionCode $CODE), firmato con la chiave di rilascio (impronta verificata).
  APK       $R/$APK_NOME   sha256 $SHA
  Manifest  $R/manifest.json   (da pubblicare come $MANIFEST_NOME)
  Mapping   $R/mapping.txt   PRIVATO: non va pubblicato
  URL       $R/url.txt   (registrato anche nell'archivio e nel tag: non cambia più)
  Archivio  $ARCH/$CODE   (copia privata: includila nei backup insieme alla chiave)
  Tag       $TAG   (solo locale)

Non è stato pubblicato nulla. $COME_PUBBLICARE
Poi controlla che ciò che è online sia identico (manifest e sha256 dell'APK):
  scripts/controlla-pubblicazione.sh $CODE
$DOPO
Prima installazione sul telefono di lei: segui «Il giorno della prima installazione» in
docs/unita/11-script-rilascio/README.md (Opzioni sviluppatore, Debug USB, Auto Blocker, un solo dispositivo).
Il comando finale è solo questo, con l'APK di $R e mai altro:
  adb install -r $ROOT/$R/$APK_NOME
Mai debug né staging, mai Android Studio, mai 'adb uninstall' (cancella i dati dell'app).
EOT
