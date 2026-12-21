# Unità 11 — script di rilascio

## Cosa e perché
`scripts/rilascia.sh <versionCode> <versionName> "<note>"` prepara in locale una versione da pubblicare: APK di release
firmato con la chiave definitiva, `manifest.json` per l'aggiornamento automatico, `mapping.txt` e una copia privata in
`~/paintlapse-rilasci/<versionCode>/`, più un tag git annotato `v<versionName>`. **Non fa push e non pubblica nulla**:
alla fine stampa i comandi che esegui tu (repository dei rilasci, `adb install -r`). Perché: pubblicare è un'azione verso
l'esterno, e un rilascio sbagliato (chiave diversa, URL vuoto, versione che non cresce, APK non firmato) rompe gli
aggiornamenti sul telefono di lei senza rimedio. Lo script controlla tutto prima di produrre qualcosa.
Cambio all'app: `-PversionCode`/`-PversionName` ora valgono anche per la release (prima solo staging); senza `-P` nulla cambia.

## Come rivederla
```
git log --oneline develop..HEAD
git diff develop...HEAD -- . ':!docs'
```
1. `app/build.gradle.kts` (fondo): `onVariants` per tutte le varianti tranne debug.
2. `scripts/rilascia.sh`: leggi nell'ordine delle sezioni numerate (argomenti → URL → versioni/archivio → git → build →
   produzione → riepilogo). I controlli stanno tutti prima di qualunque scrittura; la produzione avviene in una cartella
   temporanea, poi spostata; il tag è l'ultima cosa.
3. `UpdateManifestTest.manifestNelFormatoDelloScriptDiRilascio`: il parser vero legge un manifest nel formato dello script.
4. `docs/concetti/ciclo-di-rilascio.md`.

## Verifiche (emulatore, build reali; archivio di prova in una cartella temporanea via `PAINTLAPSE_ARCHIVIO`)
| Caso | Esito |
|---|---|
| `updateManifestUrl` vuoto (gradle.properties) | rifiutato |
| URL `http://…`; URL che finisce con `/` | rifiutati |
| versionCode uguale o minore dell'ultimo archiviato; non numerico | rifiutati |
| versionName con spazi o `/`; note vuote | rifiutati |
| working tree sporca; tag già esistente; branch `feature/…` senza `--consenti-branch` | rifiutati, nulla creato |
| URL `https://example.invalid/paintlapse/update.json`, versionCode 11 | OK in 81 s: `apksigner verify` conferma l'impronta `5a1e1279…620c`; sha256 del manifest = `sha256sum` del file; `mapping.txt` presente (53 MB); archivio identico a `rilasci/11/` con permessi 700; tag `v1.0-prova` creato; working tree pulita; `aapt2` legge versionCode 11 / `1.0-prova` |
| Rilancio con lo stesso versionCode | rifiutato (non cresce) |
| `adb install -r rilasci/11/…apk` sopra la release 1 sull'emulatore | `Success`, dati mantenuti: stessa firma, versionCode più alto |
| `scripts/verifica.sh testDebugUnitTest --tests '*UpdateManifestTest'` | OK |
Cancellati a fine verifica: tag di prova, `rilasci/`, archivio di prova. Non provato: `keystore.properties` assente (lo script si ferma
con un errore prima di compilare; non è stato simulato per non toccare il file dei segreti).

**Coerenza con l'aggiornamento (piano: «valutare»).** Non servire `rilasci/<N>/` con un server locale: la release ha nel dex
l'URL https del manifest, quindi non può leggere un server `http://127.0.0.1` (è proprio il motivo dello staging), e rifarla
con un URL locale non proverebbe più l'APK da pubblicare. Quel percorso è già coperto dall'unità 04 con `pubblica-locale.sh`.
Qui si prova ciò che è specifico: manifest coerente col parser, firma, installabilità sopra la build precedente.

## Il giorno della prima installazione
1. Crea il repository GitHub pubblico dei rilasci (solo APK e manifest, niente codice).
2. Metti in `gradle.properties` `updateManifestUrl=https://…/update.json` (l'URL pubblico **definitivo** del file: è dentro l'APK
   e non si cambia senza un nuovo rilascio) e committa.
3. Dal branch `master` (o `develop`): `scripts/rilascia.sh 1 1.0 "Prima versione"`. Leggi il riepilogo.
4. Pubblica con i comandi stampati (copia APK e manifest nel clone, commit, push). Controlla con `curl -fsSI <URL>` che l'URL risponda.
5. Sul Samsung: disattiva temporaneamente Auto Blocker, collega il telefono, `adb install -r rilasci/1/paintlapse-1.0.apk`,
   poi riattiva Auto Blocker se vuoi (ma ogni aggiornamento automatico verrà bloccato: vedi «Serve Mirko»).
6. Backup: la cartella `~/paintlapse-rilasci/` insieme alla chiave (contiene i `mapping.txt`).
Per un rilascio successivo: stesso comando con versionCode più alto (`2`, `3`…); il telefono lo prende da solo.

## Decisioni prese in autonomia
- **`--url` e `--consenti-branch`** (non nel piano). `--url` permette di provare lo script senza modificare `gradle.properties`;
  `--consenti-branch` serve a provarlo da un branch di lavoro. Alternativa scartata: variabili d'ambiente (meno visibili).
- **`updateManifestUrl` è l'URL del file manifest**, non solo la cartella: l'`apkUrl` è `<cartella>/paintlapse-<versionName>.apk`
  (assoluto, mai relativo). Il file pubblicato si chiama come l'ultimo segmento dell'URL.
- **Archivio configurabile** con `PAINTLAPSE_ARCHIVIO` (default `~/paintlapse-rilasci`), così le prove non lasciano nulla nella home.
- **Il versionCode deve crescere rispetto all'archivio**, non rispetto ai tag git: l'archivio è ciò che davvero è stato consegnato.
- **Rifiuta invece di sovrascrivere** `rilasci/<N>` e l'archivio esistenti: un rilascio già prodotto non si rifà con lo stesso numero.
- **Controllo in più:** l'URL del manifest deve comparire nel dex dell'APK (altrimenti la build ignorerebbe `-PupdateManifestUrl`).
- Il piano diceva `scripts/verifica.sh` e `assembleRelease`: sono due build separate (la prima, debug+lint+test, non porta i `-P`).

## Concetti
[ciclo-di-rilascio.md](../../concetti/ciclo-di-rilascio.md) (nuovo), [firma-apk.md](../../concetti/firma-apk.md),
[build-debug-release-r8.md](../../concetti/build-debug-release-r8.md), [build-type-staging.md](../../concetti/build-type-staging.md).
